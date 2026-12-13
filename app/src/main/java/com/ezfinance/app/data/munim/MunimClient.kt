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
    /** Provider finish reason (stop/tool_calls/length/content_filter…), when reported. */
    val finishReason: String? = null,
)

data class MunimToolDef(val name: String, val description: String, val parametersJson: String)

class MunimException(
    message: String,
    val status: Int? = null,
    /** Parsed Retry-After seconds (429s), when the provider sent a plain-seconds header. */
    val retryAfterSeconds: Int? = null,
) : Exception(message)

/** Parses a Retry-After header: plain non-negative seconds only, else null. */
fun parseRetryAfterSeconds(header: String?): Int? {
    val value = header?.trim()?.toIntOrNull() ?: return null
    return value.takeIf { it >= 0 }
}

private fun munimUsageOf(root: kotlinx.serialization.json.JsonObject): MunimUsage? {
    val usageObj = root["usage"]?.jsonObject
    fun usageInt(vararg names: String): Int? = names.firstNotNullOfOrNull { name ->
        usageObj?.get(name)?.jsonPrimitive?.contentOrNull?.toIntOrNull()
    }
    return MunimUsage(
        inputTokens = usageInt("prompt_tokens", "input_tokens"),
        outputTokens = usageInt("completion_tokens", "output_tokens"),
        totalTokens = usageInt("total_tokens"),
    ).takeIf { it.inputTokens != null || it.outputTokens != null || it.totalTokens != null }
}

/**
 * Pure SSE delta assembler (Phase 2): joins content deltas, fragmented
 * tool_calls (by index, arguments concatenated), finish_reason and usage
 * chunks into one [MunimReply]. Reasoning-only deltas are ignored.
 * [accept] returns false on the `[DONE]` sentinel.
 */
class MunimStreamAssembler {
    private val text = StringBuilder()
    private val toolCalls = sortedMapOf<Int, Triple<String?, String?, StringBuilder>>()
    private var finishReasonValue: String? = null
    private var usageValue: MunimUsage? = null
    private var done = false

    /** Text added by the most recent [accept] call (for live bubble updates). */
    var lastDeltaText: String? = null
        private set

    fun accept(payload: String): Boolean {
        lastDeltaText = null
        if (done) return false
        if (payload.trim() == "[DONE]") {
            done = true
            return false
        }
        val root = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return true
        munimUsageOf(root)?.let { usageValue = it }
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return true
        choice["finish_reason"]?.jsonPrimitive?.contentOrNull?.let { finishReasonValue = it }
        val delta = choice["delta"]?.jsonObject ?: return true
        delta["content"]?.jsonPrimitive?.contentOrNull?.let { chunk ->
            text.append(chunk)
            lastDeltaText = chunk
        }
        delta["tool_calls"]?.jsonArray?.forEach { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@forEach
            val index = obj["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: toolCalls.size
            val existing = toolCalls[index]
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: existing?.first
            val fn = obj["function"]?.jsonObject
            val name = fn?.get("name")?.jsonPrimitive?.contentOrNull ?: existing?.second
            val args = existing?.third ?: StringBuilder()
            fn?.get("arguments")?.jsonPrimitive?.contentOrNull?.let { args.append(it) }
            toolCalls[index] = Triple(id, name, args)
        }
        return true
    }

    fun toReply(): MunimReply = MunimReply(
        message = MunimChatMessage(
            role = "assistant",
            content = text.toString(),
            toolCalls = toolCalls.values.mapNotNull { (id, name, args) ->
                val toolName = name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                MunimToolCall(
                    id = id?.takeIf { it.isNotBlank() } ?: toolName,
                    name = toolName,
                    argumentsJson = args.toString().ifBlank { "{}" },
                )
            },
        ),
        usage = usageValue,
        finishReason = finishReasonValue,
    )
}

/**
 * OpenAI-compatible chat client over HttpURLConnection (no new dependency).
 * HTTPS only (localhost exempt for local gateways). The key is sent only to
 * the configured base URL; model output is treated as untrusted data by the
 * agent loop. Non-streaming in this build; Cancel disconnects the call.
 */
class MunimClient(private val io: CoroutineDispatcher = Dispatchers.IO) {

    companion object {
        /** Hard cap on any provider response body (chars read as UTF-8 text). */
        const val MAX_RESPONSE_CHARS = 2_000_000
    }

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
        stream: Boolean = true,
        onTextDelta: (String) -> Unit = {},
    ): MunimReply = withContext(io) {
        val body = buildJsonObject {
            put("model", profile.model)
            put("stream", stream)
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
        val url = endpoint(profile.baseUrl, "chat/completions")
        if (stream) {
            postStream(url, apiKey, body.toString(), profile, onTextDelta)
        } else {
            parseReply(postJson(url, apiKey, body.toString(), profile.preset == MunimPreset.ANTHROPIC || profile.preset == MunimPreset.CUSTOM_ANTHROPIC))
        }
    }

    /** Tiny non-streaming chat ping: true when the endpoint answers at all. */
    suspend fun probeChat(profile: MunimProfile, apiKey: String, messages: List<MunimChatMessage>, tools: List<MunimToolDef>): Boolean =
        runCatching { chat(profile, apiKey, messages, tools, stream = false) }.isSuccess

    /** Capability probe (Phase 2): does this model accept tool definitions? */
    suspend fun probeTools(profile: MunimProfile, apiKey: String): Boolean = probeChat(
        profile, apiKey,
        listOf(MunimChatMessage("user", "Reply with OK.")),
        listOf(MunimToolDef("ping", "Reply pong.", """{"type":"object","properties":{},"required":[],"additionalProperties":false}""")),
    )

    /** Capability probe (Phase 2): does this model accept image content? */
    suspend fun probeVision(profile: MunimProfile, apiKey: String): Boolean = probeChat(
        profile, apiKey,
        listOf(
            MunimChatMessage(
                "user", "Describe this image in one word.",
                imageDataUrls = listOf("data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8Xw8AAwMCAO+ip1sAAAAASUVORK5CYII="),
            ),
        ),
        emptyList(),
    )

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
                applyAnthropicHeader(this, isAnthropicCompat(profile))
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

    private fun applyAnthropicHeader(conn: HttpURLConnection, anthropicCompat: Boolean) {
        // Official Anthropic OpenAI-compat layer expects the version header.
        if (anthropicCompat) conn.setRequestProperty("anthropic-version", "2023-06-01")
    }

    private fun isAnthropicCompat(profile: MunimProfile): Boolean =
        profile.preset == MunimPreset.ANTHROPIC || profile.preset == MunimPreset.CUSTOM_ANTHROPIC

    /** Reads at most [maxChars] chars; throws past the cap instead of OOM-ing on a hostile endpoint. */
    private fun readCappedText(input: java.io.InputStream, maxChars: Int): String {
        val out = StringBuilder()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            out.append(String(buffer, 0, read, Charsets.UTF_8))
            if (out.length > maxChars) throw MunimException("Provider response exceeded the ${maxChars / 1_000_000}MB safety cap")
        }
        return out.toString()
    }

    private fun providerError(conn: HttpURLConnection, code: Int, body: String): MunimException {
        val detail = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull()
        return MunimException(
            detail ?: "Provider returned HTTP $code",
            code,
            parseRetryAfterSeconds(conn.getHeaderField("Retry-After")),
        )
    }

    private fun postJson(url: String, apiKey: String, payload: String, anthropicCompat: Boolean = false): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            applyAnthropicHeader(this, anthropicCompat)
            connectTimeout = 30_000
            readTimeout = 120_000
        }
        connection = conn
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val text = conn.errorStream?.let { runCatching { readCappedText(it, 64_000) }.getOrDefault("") }.orEmpty()
                throw providerError(conn, code, text)
            }
            return conn.inputStream.use { readCappedText(it, MAX_RESPONSE_CHARS) }
        } finally {
            connection = null
            conn.disconnect()
        }
    }

    /**
     * SSE streaming POST (Phase 2). Falls back to plain-JSON parsing when a
     * provider ignores `stream:true` and answers with a normal JSON body.
     * Mid-stream failures throw [MunimException] — the caller discards the
     * partial segment (live bubble removed, next profile retries).
     */
    private fun postStream(
        url: String,
        apiKey: String,
        payload: String,
        profile: MunimProfile,
        onTextDelta: (String) -> Unit,
    ): MunimReply {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream")
            applyAnthropicHeader(this, isAnthropicCompat(profile))
            connectTimeout = 30_000
            readTimeout = 180_000
        }
        connection = conn
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val text = conn.errorStream?.let { runCatching { readCappedText(it, 64_000) }.getOrDefault("") }.orEmpty()
                throw providerError(conn, code, text)
            }
            val assembler = MunimStreamAssembler()
            val jsonFallback = StringBuilder()
            var totalChars = 0
            var mode: String? = null // "sse" | "json"
            conn.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    totalChars += line.length + 1
                    if (totalChars > MAX_RESPONSE_CHARS) {
                        throw MunimException("Provider response exceeded the 2MB safety cap")
                    }
                    val trimmed = line.trim()
                    if (mode == null) {
                        if (trimmed.isEmpty()) continue
                        mode = if (trimmed.startsWith("data:")) "sse" else "json"
                    }
                    if (mode == "json") {
                        jsonFallback.append(line).append('\n')
                    } else if (trimmed.startsWith("data:")) {
                        val stillGoing = assembler.accept(trimmed.removePrefix("data:").trim())
                        assembler.lastDeltaText?.let(onTextDelta)
                        if (!stillGoing) break
                    }
                }
            }
            return if (mode == "json") parseReply(jsonFallback.toString()) else assembler.toReply()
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
        val finishReason = choices.firstOrNull()?.jsonObject
            ?.get("finish_reason")?.jsonPrimitive?.contentOrNull
        return MunimReply(
            message = MunimChatMessage(role = "assistant", content = content, toolCalls = toolCalls),
            usage = munimUsageOf(root),
            finishReason = finishReason,
        )
    }
}
