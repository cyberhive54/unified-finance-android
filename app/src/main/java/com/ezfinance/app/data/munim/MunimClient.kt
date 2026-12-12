package com.ezfinance.app.data.munim

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.HttpURLConnection
import java.net.URL

data class MunimToolCall(val id: String, val name: String, val argumentsJson: String)

data class MunimChatMessage(
    val role: String,
    val content: String,
    val toolCalls: List<MunimToolCall> = emptyList(),
    val toolCallId: String? = null,
    /** Vision payload (user messages only): data URLs sent as image_url parts. */
    val imageDataUrls: List<String> = emptyList(),
)

/** Normalized token usage (OpenAI prompt/completion and Anthropic input/output spellings). */
data class MunimUsage(
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
) {
    fun resolvedTotal(): Int? =
        totalTokens ?: if (inputTokens != null && outputTokens != null) inputTokens + outputTokens else null
}

fun addUsage(acc: MunimUsage?, next: MunimUsage?): MunimUsage? {
    if (next == null) return acc
    if (acc == null) return next
    fun sum(a: Int?, b: Int?): Int? = if (a == null && b == null) null else (a ?: 0) + (b ?: 0)
    val input = sum(acc.inputTokens, next.inputTokens)
    val output = sum(acc.outputTokens, next.outputTokens)
    return MunimUsage(
        inputTokens = input,
        outputTokens = output,
        // Once both sides are known their sum is the accurate total; otherwise
        // fall back to summing provider-reported totals.
        totalTokens = if (input != null && output != null) input + output else sum(acc.totalTokens, next.totalTokens),
    )
}

data class MunimReply(
    val message: MunimChatMessage,
    val usage: MunimUsage? = null,
)

data class MunimToolDef(val name: String, val description: String, val parametersJson: String)

class MunimException(message: String, val status: Int? = null) : Exception(message)

/**
 * OpenAI-compatible chat client over HttpURLConnection (no new dependency).
 * HTTPS only (localhost exempt for local gateways). The key is sent only to
 * the configured base URL; model output is treated as untrusted data by the
 * agent loop. Non-streaming in this build; Cancel disconnects the call.
 */
class MunimClient(private val io: CoroutineDispatcher = Dispatchers.IO) {

    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var connection: HttpURLConnection? = null

    fun cancel() {
        runCatching { connection?.disconnect() }
    }

    fun endpoint(baseUrl: String, path: String): String {
        val base = baseUrl.trim().trimEnd('/')
        require(base.startsWith("https://") || base.startsWith("http://localhost") || base.startsWith("http://127.0.0.1")) {
            "Munim endpoint must use HTTPS"
        }
        val suffix = if (base.endsWith("/chat/completions") && path == "chat/completions") "" else "/$path"
        return if (suffix.isEmpty()) base else base + suffix
    }

    suspend fun chat(
        profile: MunimProfile,
        apiKey: String,
        messages: List<MunimChatMessage>,
        tools: List<MunimToolDef>,
    ): MunimReply = withContext(io) {
        val body = buildJsonObject {
            put("model", profile.model)
            // No temperature: newer Anthropic-compat models reject temp < 1 (400).
            putJsonArray("messages") {
                messages.forEach { message ->
                    val entry = buildJsonObject {
                        put("role", message.role)
                        if (message.role == "tool") {
                            put("content", message.content)
                            message.toolCallId?.let { put("tool_call_id", it) }
                        } else if (message.imageDataUrls.isNotEmpty()) {
                            putJsonArray("content") {
                                add(buildJsonObject {
                                    put("type", "text")
                                    put("text", message.content)
                                })
                                message.imageDataUrls.forEach { url ->
                                    add(buildJsonObject {
                                        put("type", "image_url")
                                        putJsonObject("image_url") { put("url", url) }
                                    })
                                }
                            }
                        } else {
                            put("content", message.content)
                        }
                        if (message.toolCalls.isNotEmpty()) {
                            putJsonArray("tool_calls") {
                                message.toolCalls.forEach { call ->
                                    add(buildJsonObject {
                                        put("id", call.id)
                                        put("type", "function")
                                        putJsonObject("function") {
                                            put("name", call.name)
                                            put("arguments", call.argumentsJson)
                                        }
                                    })
                                }
                            }
                        }
                    }
                    add(entry)
                }
            }
            if (tools.isNotEmpty()) {
                putJsonArray("tools") {
                    tools.forEach { tool ->
                        add(buildJsonObject {
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tool.name)
                                put("description", tool.description)
                                put("parameters", json.parseToJsonElement(tool.parametersJson))
                            }
                        })
                    }
                }
            }
        }
        val response = postJson(endpoint(profile.baseUrl, "chat/completions"), apiKey, body.toString())
        parseReply(response)
    }

    /** OpenRouter's public model list (no auth), sorted slugs. Cached by the caller. */
    suspend fun fetchOpenRouterModels(): List<String> = withContext(io) {
        val url = endpoint(MunimPreset.OPENROUTER.baseUrl, "models")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        connection = conn
        try {
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw MunimException("OpenRouter returned HTTP $code", code)
            val data = runCatching { json.parseToJsonElement(text).jsonObject["data"]?.jsonArray }.getOrNull()
            data?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                ?.filter { it.isNotBlank() }?.sorted().orEmpty()
        } finally {
            connection = null
            conn.disconnect()
        }
    }

    suspend fun testConnection(profile: MunimProfile, apiKey: String): Result<String> = runCatching {
        withContext(io) {
            val url = endpoint(profile.baseUrl, "models")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $apiKey")
                connectTimeout = 15_000
                readTimeout = 15_000
            }
            connection = conn
            try {
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) error("Endpoint returned HTTP $code")
                if ("${profile.model}" !in text && profile.model.isNotBlank()) {
                    "Connected. Note: model '${profile.model}' was not listed by /models."
                } else {
                    "Connected to ${profile.baseUrl}."
                }
            } finally {
                connection = null
                conn.disconnect()
            }
        }
    }

    private fun postJson(url: String, apiKey: String, payload: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 30_000
            readTimeout = 120_000
        }
        connection = conn
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching {
                    json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                }.getOrNull()
                throw MunimException(detail ?: "Provider returned HTTP $code", code)
            }
            return text
        } finally {
            connection = null
            conn.disconnect()
        }
    }

    private fun parseReply(responseText: String): MunimReply {
        val root = runCatching { json.parseToJsonElement(responseText).jsonObject }
            .getOrElse { throw MunimException("Provider returned unreadable JSON") }
        val choices = root["choices"]?.jsonArray
            ?: throw MunimException("Provider response had no choices")
        val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
            ?: throw MunimException("Provider response had no message")
        val content = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val toolCalls = message["tool_calls"]?.let { element ->
            runCatching {
                (element as JsonArray).mapNotNull { item ->
                    val obj = item.jsonObject
                    val fn = obj["function"]?.jsonObject ?: return@mapNotNull null
                    MunimToolCall(
                        id = obj["id"]?.jsonPrimitive?.contentOrNull ?: fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        name = fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        argumentsJson = fn["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}",
                    ).takeIf { it.name.isNotBlank() }
                }
            }.getOrDefault(emptyList())
        }.orEmpty()
        val usageObj = root["usage"]?.jsonObject
        fun usageInt(vararg names: String): Int? = names.firstNotNullOfOrNull { name ->
            usageObj?.get(name)?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        }
        val usage = MunimUsage(
            inputTokens = usageInt("prompt_tokens", "input_tokens"),
            outputTokens = usageInt("completion_tokens", "output_tokens"),
            totalTokens = usageInt("total_tokens"),
        ).takeIf { it.inputTokens != null || it.outputTokens != null || it.totalTokens != null }
        return MunimReply(
            message = MunimChatMessage(role = "assistant", content = content, toolCalls = toolCalls),
            usage = usage,
        )
    }
}
