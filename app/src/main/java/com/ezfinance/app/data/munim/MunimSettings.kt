package com.ezfinance.app.data.munim

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.munimDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_munim")

/**
 * Provider presets (verified 2026-12-12, see project planning/munim-providers.md).
 * All speak OpenAI-format chat/completions. `vision` is a heuristic used only to
 * order the fallback chain when an image is attached (skip text-only models first).
 */
enum class MunimPreset(
    val label: String,
    val baseUrl: String,
    val models: List<String>,
    val defaultModel: String,
    val vision: Boolean,
    val custom: Boolean = false,
    val baseEditable: Boolean = false,
    val dynamicModels: Boolean = false,
) {
    OPENAI(
        "OpenAI", "https://api.openai.com/v1",
        listOf("gpt-6.2-sol", "gpt-6.1-terra", "gpt-6-luna", "gpt-6.3-astra"),
        "gpt-6.2-sol", vision = true,
    ),
    ANTHROPIC(
        "Anthropic", "https://api.anthropic.com/v1",
        listOf("claude-haiku-5-5", "claude-sonnet-5-5", "claude-opus-5-5", "claude-sonnet-4-6"),
        "claude-haiku-5-5", vision = true,
    ),
    GEMINI(
        "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai",
        listOf("gemini-3.8-flash", "gemini-4-hydrogen", "gemini-4-neon", "gemini-3.1-flash-lite"),
        "gemini-3.8-flash", vision = true,
    ),
    OPENROUTER(
        "OpenRouter", "https://openrouter.ai/api/v1",
        emptyList(), "", vision = true, dynamicModels = true,
    ),
    DEEPSEEK(
        "DeepSeek", "https://api.deepseek.com",
        listOf("deepseek-flash", "deepseek-v4-pro"),
        "deepseek-flash", vision = false,
    ),
    QWEN(
        "Qwen", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        listOf("qwen3.8-plus", "qwen4-max", "qwen3.8-max", "qwen3.8-flash"),
        "qwen3.8-plus", vision = false, baseEditable = true,
    ),
    ZAI(
        "Z.ai (GLM)", "https://api.z.ai/api/paas/v4",
        listOf("glm-5.4", "glm-5.3", "glm-5.3-flash"),
        "glm-5.4", vision = false,
    ),
    MISTRAL(
        "Mistral", "https://api.mistral.ai/v1",
        listOf("mistral-large-4-0", "mistral-small-4-0-26-03", "ministral-3-8b-25-12", "magistral-medium-latest"),
        "mistral-small-4-0-26-03", vision = true,
    ),
    XAI(
        "xAI (Grok)", "https://api.x.ai/v1",
        listOf("grok-4.7", "grok-4.6", "grok-4.3", "grok-4.20-0309-non-reasoning"),
        "grok-4.3", vision = true,
    ),
    GROQ(
        "Groq", "https://api.groq.com/openai/v1",
        listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b"),
        "llama-3.3-70b-versatile", vision = false,
    ),
    CUSTOM_OPENAI("Custom (OpenAI)", "", emptyList(), "", vision = true, custom = true),
    CUSTOM_ANTHROPIC("Custom (Anthropic)", "", emptyList(), "", vision = true, custom = true),
    ;

    companion object {
        /** Lookup by stored id; the legacy single CUSTOM preset maps to CUSTOM_OPENAI. */
        fun byId(id: String): MunimPreset = when (id.trim().uppercase()) {
            "CUSTOM" -> CUSTOM_OPENAI
            else -> entries.firstOrNull { it.name == id.trim().uppercase() } ?: OPENAI
        }
    }
}

/** One saved provider profile (no secret material — keys live per-profile in the Keystore layer). */
@Serializable
data class MunimProfile(
    val id: String,
    val presetId: String,
    val baseUrl: String,
    val model: String,
) {
    val preset: MunimPreset get() = MunimPreset.byId(presetId)
    val label: String get() = "${preset.label} · $model"
}

/** Answer-format instruction appended to the system prompt (mock contract, munim-providers.md). */
enum class MunimFormatMode(val label: String, val instruction: String) {
    AUTO(
        "Auto · Markdown + tables",
        "Formatting: answer in Markdown. Tabular data (transactions, balances, budgets, any list of items with numbers) MUST be a Markdown table with a header row — never prose lists of numbers, never raw CSV. Use short bullet lists for non-tabular points, **bold** for amounts and names, `inline code` for ids. Emit raw JSON only inside a ```json fence when the user explicitly asks for raw/JSON data, and CSV only inside a ```csv fence. Keep prose concise.",
    ),
    TABLES(
        "Tables-first",
        "Formatting: prefer a Markdown table for ANY list of items or numbers, with a header row. Keep surrounding prose to one short sentence. No raw JSON or CSV in prose; fenced ```json / ```csv only if the user explicitly asks.",
    ),
    JSON(
        "JSON",
        "Formatting: return structured data as a single ```json fenced block (valid JSON, clear keys). Keep any prose outside the fence to one short sentence. Arrays of rows belong in JSON, not tables or CSV.",
    ),
    CSV(
        "CSV",
        "Formatting: return tabular data as a ```csv fenced block with a header row (comma-separated, no markdown pipes). Keep any prose outside the fence to one short sentence.",
    ),
    PLAIN(
        "Plain text",
        "Formatting: plain sentences only. No Markdown, no tables, no lists with dashes, no code fences. State numbers inline in short sentences.",
    ),
}

fun formatInstructionFor(mode: MunimFormatMode): String = "\n\n" + mode.instruction

data class MunimSettings(
    val profiles: List<MunimProfile> = emptyList(),
    val maxSteps: Int = 8,
    val maxToolCallsPerMessage: Int = 10,
    val formatMode: MunimFormatMode = MunimFormatMode.AUTO,
)

private val profilesJson = Json { ignoreUnknownKeys = true }

fun serializeProfiles(profiles: List<MunimProfile>): String =
    profilesJson.encodeToString(ListSerializer(MunimProfile.serializer()), profiles)

fun parseProfiles(json: String?): List<MunimProfile> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        profilesJson.decodeFromString(ListSerializer(MunimProfile.serializer()), json)
    }.getOrDefault(emptyList())
}

/**
 * Fallback order for a turn. Without images the saved order is the chain
 * (first profile = default). With images, text-only profiles are dropped
 * entirely when at least one vision-capable profile exists (P0 hardening:
 * they would 400 on `image_url` content after a vision profile failed auth,
 * wasting the turn). With no vision profile at all the chain is kept so the
 * provider error stays visible instead of a silent no-op.
 */
fun orderedProfiles(
    profiles: List<MunimProfile>,
    hasImages: Boolean,
    probedVision: (profileId: String) -> Boolean? = { null },
): List<MunimProfile> {
    if (!hasImages) return profiles
    // Probed capability (Phase 2) wins over the preset heuristic when known.
    val vision = profiles.filter { probedVision(it.id) ?: it.preset.vision }
    return vision.ifEmpty { profiles }
}

/** Cached per-profile capability probe results (Settings → Test). Null = unknown. */
data class MunimProbe(
    val toolsOk: Boolean?,
    val visionOk: Boolean?,
    val probedAt: Long = 0L,
)

/**
 * Request-time view of [messages]: image payloads are attached only to the
 * latest user message. History itself keeps its images untouched so a
 * provider fallback within the same turn can resend them, while later turns
 * (where the image message is no longer latest) stop re-billing every past
 * attachment on every request.
 */
fun withImagesOnlyOnLatestUserTurn(messages: List<MunimChatMessage>): List<MunimChatMessage> {
    val lastUserIndex = messages.indexOfLast { it.role == "user" }
    return messages.mapIndexed { index, message ->
        if (index == lastUserIndex || message.imageDataUrls.isEmpty()) message
        else message.copy(imageDataUrls = emptyList())
    }
}

/** Transport/HTTP failures worth trying the next profile on. Null status = network/timeout. */
fun isFallbackError(status: Int?): Boolean =
    status == null || status == 401 || status == 403 || status == 404 || status == 429 || status >= 500

/** An attachment as handed to the agent loop (pure payload; UI bitmaps stay in the sheet layer). */
data class MunimAttachmentPayload(
    val name: String,
    val isImage: Boolean,
    val dataUrl: String?,
    val text: String?,
    /** Additional page images (PDF renders) after [dataUrl]. */
    val extraDataUrls: List<String> = emptyList(),
)

/**
 * Builds the user message for a turn: doc contents quoted under
 * `[Attached file: name]` (untrusted data), image data URLs collected for
 * the content-array payload.
 */
fun composeUserMessage(text: String, payloads: List<MunimAttachmentPayload>): Pair<String, List<String>> {
    val urls = payloads.filter { it.isImage }.flatMap { payload ->
        listOfNotNull(payload.dataUrl?.takeIf { it.isNotBlank() }) + payload.extraDataUrls.filter { it.isNotBlank() }
    }
    var out = text
    payloads.filter { !it.isImage }.forEach { doc ->
        out += "\n\n[Attached file: ${doc.name}]" +
            if (!doc.text.isNullOrBlank()) "\n${doc.text}" else "\n(file content not included)"
    }
    return out to urls
}

/**
 * BYOK profiles + caps + format. API keys exist only as Android Keystore
 * AES/GCM ciphertext (Base64 iv:cipher) in DataStore — one entry per profile
 * id, never plaintext, never synced, never logged. Cleared on sign-out.
 * The pre-profiles single-key storage (legacy preset/base/model + one key)
 * is migrated in-memory: it surfaces as profile id "legacy" until the user
 * saves a profiles list, and its key keeps working for that profile.
 */
class MunimStore(private val context: Context) {

    private object Keys {
        val PRESET = stringPreferencesKey("preset")
        val BASE_URL = stringPreferencesKey("base_url")
        val MODEL = stringPreferencesKey("model")
        val MAX_STEPS = intPreferencesKey("max_steps")
        val MAX_TOOL_CALLS = intPreferencesKey("max_tool_calls")
        val ENCRYPTED_KEY = stringPreferencesKey("api_key_enc")
        val PROFILES_JSON = stringPreferencesKey("profiles_json")
        val FORMAT_MODE = stringPreferencesKey("format_mode")
        val OR_MODELS_CACHE = stringPreferencesKey("openrouter_models_cache")
    }

    private fun keyFor(profileId: String) = stringPreferencesKey("key_$profileId")
    private fun probeToolsKey(profileId: String) = booleanPreferencesKey("probe_tools_$profileId")
    private fun probeVisionKey(profileId: String) = booleanPreferencesKey("probe_vision_$profileId")
    private fun probeAtKey(profileId: String) = longPreferencesKey("probe_at_$profileId")

    val settings: Flow<MunimSettings> = context.munimDataStore.data.map { prefs ->
        val legacyPreset = MunimPreset.byId(prefs[Keys.PRESET] ?: MunimPreset.OPENAI.name)
        val profiles = if (prefs.contains(Keys.PROFILES_JSON)) {
            parseProfiles(prefs[Keys.PROFILES_JSON])
        } else {
            listOf(
                MunimProfile(
                    id = LEGACY_PROFILE_ID,
                    presetId = legacyPreset.name,
                    baseUrl = prefs[Keys.BASE_URL] ?: legacyPreset.baseUrl,
                    model = prefs[Keys.MODEL] ?: legacyPreset.defaultModel,
                ),
            )
        }
        val format = runCatching {
            MunimFormatMode.valueOf(prefs[Keys.FORMAT_MODE] ?: MunimFormatMode.AUTO.name)
        }.getOrDefault(MunimFormatMode.AUTO)
        MunimSettings(
            profiles = profiles,
            maxSteps = (prefs[Keys.MAX_STEPS] ?: 8).coerceIn(1, 20),
            maxToolCallsPerMessage = (prefs[Keys.MAX_TOOL_CALLS] ?: 10).coerceIn(1, 30),
            formatMode = format,
        )
    }

    suspend fun saveProfiles(profiles: List<MunimProfile>) {
        context.munimDataStore.edit { it[Keys.PROFILES_JSON] = serializeProfiles(profiles) }
    }

    suspend fun saveConfig(settings: MunimSettings) {
        context.munimDataStore.edit { prefs ->
            prefs[Keys.PROFILES_JSON] = serializeProfiles(settings.profiles)
            prefs[Keys.MAX_STEPS] = settings.maxSteps.coerceIn(1, 20)
            prefs[Keys.MAX_TOOL_CALLS] = settings.maxToolCallsPerMessage.coerceIn(1, 30)
            prefs[Keys.FORMAT_MODE] = settings.formatMode.name
        }
    }

    suspend fun setFormatMode(mode: MunimFormatMode) {
        context.munimDataStore.edit { it[Keys.FORMAT_MODE] = mode.name }
    }

    suspend fun saveKeyFor(profileId: String, plaintext: String) {
        val stored = encrypt(plaintext)
        context.munimDataStore.edit { it[keyFor(profileId)] = stored }
    }

    suspend fun loadKeyFor(profileId: String): String? {
        val prefs = context.munimDataStore.data.first()
        val stored = prefs[keyFor(profileId)]
            ?: if (profileId == LEGACY_PROFILE_ID) prefs[Keys.ENCRYPTED_KEY] else null
        if (stored == null) return null
        return decrypt(stored)
    }

    suspend fun hasKeyFor(profileId: String): Boolean {
        val prefs = context.munimDataStore.data.first()
        if (!prefs[keyFor(profileId)].isNullOrBlank()) return true
        return profileId == LEGACY_PROFILE_ID && !prefs[Keys.ENCRYPTED_KEY].isNullOrBlank()
    }

    suspend fun deleteKeyFor(profileId: String) {
        context.munimDataStore.edit { prefs ->
            prefs.remove(keyFor(profileId))
            prefs.remove(probeToolsKey(profileId))
            prefs.remove(probeVisionKey(profileId))
            prefs.remove(probeAtKey(profileId))
            if (profileId == LEGACY_PROFILE_ID) prefs.remove(Keys.ENCRYPTED_KEY)
        }
    }

    /** Persists capability-probe results for one profile (device-local, no secrets). */
    suspend fun saveProbe(profileId: String, toolsOk: Boolean, visionOk: Boolean) {
        context.munimDataStore.edit { prefs ->
            prefs[probeToolsKey(profileId)] = toolsOk
            prefs[probeVisionKey(profileId)] = visionOk
            prefs[probeAtKey(profileId)] = System.currentTimeMillis()
        }
    }

    /** Drops cached probe results (profile model/key changed — results are stale). */
    suspend fun clearProbe(profileId: String) {
        context.munimDataStore.edit { prefs ->
            prefs.remove(probeToolsKey(profileId))
            prefs.remove(probeVisionKey(profileId))
            prefs.remove(probeAtKey(profileId))
        }
    }

    suspend fun probeFor(profileId: String): MunimProbe? {
        val prefs = context.munimDataStore.data.first()
        val tools = prefs[probeToolsKey(profileId)]
        val vision = prefs[probeVisionKey(profileId)]
        if (tools == null && vision == null) return null
        return MunimProbe(tools, vision, prefs[probeAtKey(profileId)] ?: 0L)
    }

    suspend fun allProbes(): Map<String, MunimProbe> {
        val prefs = context.munimDataStore.data.first()
        return prefs.asMap().entries
            .filter { (key, _) -> key.name.startsWith("probe_tools_") }
            .associate { (key, _) ->
                val profileId = key.name.removePrefix("probe_tools_")
                val probe = MunimProbe(
                    toolsOk = prefs[probeToolsKey(profileId)],
                    visionOk = prefs[probeVisionKey(profileId)],
                    probedAt = prefs[probeAtKey(profileId)] ?: 0L,
                )
                profileId to probe
            }
    }

    /** Legacy single-key wrappers (the synthesized "legacy" profile). */
    suspend fun saveKey(plaintext: String) = saveKeyFor(LEGACY_PROFILE_ID, plaintext)
    suspend fun loadKey(): String? = loadKeyFor(LEGACY_PROFILE_ID)

    /** True when any profile (or the legacy slot) has a key on this device. */
    suspend fun hasKey(): Boolean {
        val prefs = context.munimDataStore.data.first()
        if (!prefs[Keys.ENCRYPTED_KEY].isNullOrBlank()) return true
        return prefs.asMap().entries.any { (key, value) ->
            key.name.startsWith("key_") && value is String && value.isNotBlank()
        }
    }

    /** Removes every stored key (sign-out). Profile list/caps/format are kept. */
    suspend fun clearKey() {
        context.munimDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_KEY)
            prefs.asMap().keys
                .filter { it.name.startsWith("key_") || it.name.startsWith("probe_") }
                .forEach { prefs.remove(it) }
        }
        // Phase 3: persisted chat history is wiped with sign-out so the next
        // account on this device never restores the previous user's context.
        runCatching { MunimHistoryStore(context).clear() }
    }

    suspend fun cachedOpenRouterModels(): List<String> =
        context.munimDataStore.data.first()[Keys.OR_MODELS_CACHE]
            ?.split("\n")?.filter { it.isNotBlank() }
            .orEmpty()

    suspend fun cacheOpenRouterModels(models: List<String>) {
        context.munimDataStore.edit { it[Keys.OR_MODELS_CACHE] = models.joinToString("\n") }
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = Base64.encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$encrypted"
    }

    private fun decrypt(stored: String): String? {
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                key(),
                GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ALIAS = "munim_byok_key_v1"
        const val LEGACY_PROFILE_ID = "legacy"
    }
}
