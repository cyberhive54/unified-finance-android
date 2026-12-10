package com.ezfinance.app.data.munim

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.munimDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_munim")

enum class MunimPreset(val label: String, val baseUrl: String, val defaultModel: String) {
    OPENAI("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    ANTHROPIC("Anthropic-compatible", "https://api.anthropic.com/v1", "claude-3-5-haiku-latest"),
    GEMINI("Gemini-compatible", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash"),
    CUSTOM("Custom", "", ""),
}

data class MunimSettings(
    val preset: MunimPreset = MunimPreset.OPENAI,
    val baseUrl: String = MunimPreset.OPENAI.baseUrl,
    val model: String = MunimPreset.OPENAI.defaultModel,
    val maxSteps: Int = 8,
    val maxToolCallsPerMessage: Int = 10,
)

/**
 * BYOK key + provider settings. The API key exists only as an Android Keystore
 * AES/GCM ciphertext (Base64 iv:cipher) in DataStore — never plaintext, never
 * synced, never logged. Cleared on sign-out and from Settings.
 */
class MunimStore(private val context: Context) {

    private object Keys {
        val PRESET = stringPreferencesKey("preset")
        val BASE_URL = stringPreferencesKey("base_url")
        val MODEL = stringPreferencesKey("model")
        val MAX_STEPS = intPreferencesKey("max_steps")
        val MAX_TOOL_CALLS = intPreferencesKey("max_tool_calls")
        val ENCRYPTED_KEY = stringPreferencesKey("api_key_enc")
    }

    val settings: Flow<MunimSettings> = context.munimDataStore.data.map { prefs ->
        val preset = runCatching {
            MunimPreset.valueOf(prefs[Keys.PRESET] ?: MunimPreset.OPENAI.name)
        }.getOrDefault(MunimPreset.OPENAI)
        MunimSettings(
            preset = preset,
            baseUrl = prefs[Keys.BASE_URL] ?: preset.baseUrl,
            model = prefs[Keys.MODEL] ?: preset.defaultModel,
            maxSteps = (prefs[Keys.MAX_STEPS] ?: 8).coerceIn(1, 20),
            maxToolCallsPerMessage = (prefs[Keys.MAX_TOOL_CALLS] ?: 10).coerceIn(1, 30),
        )
    }

    suspend fun setSettings(settings: MunimSettings) {
        context.munimDataStore.edit { prefs ->
            prefs[Keys.PRESET] = settings.preset.name
            prefs[Keys.BASE_URL] = settings.baseUrl.trim()
            prefs[Keys.MODEL] = settings.model.trim()
            prefs[Keys.MAX_STEPS] = settings.maxSteps.coerceIn(1, 20)
            prefs[Keys.MAX_TOOL_CALLS] = settings.maxToolCallsPerMessage.coerceIn(1, 30)
        }
    }

    suspend fun saveKey(plaintext: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = Base64.encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        context.munimDataStore.edit { it[Keys.ENCRYPTED_KEY] = "$iv:$encrypted" }
    }

    suspend fun loadKey(): String? {
        val stored = context.munimDataStore.data.first()[Keys.ENCRYPTED_KEY] ?: return null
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

    suspend fun hasKey(): Boolean =
        !context.munimDataStore.data.first()[Keys.ENCRYPTED_KEY].isNullOrBlank()

    suspend fun clearKey() {
        context.munimDataStore.edit { it.remove(Keys.ENCRYPTED_KEY) }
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
    }
}
