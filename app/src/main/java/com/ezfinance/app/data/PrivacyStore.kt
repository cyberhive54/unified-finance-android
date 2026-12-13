package com.ezfinance.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.privacyDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_privacy")

/**
 * Privacy & Lock prefs (Settings redesign). Device-local only: the PIN is stored
 * as a salted SHA-256 hash — never plaintext — and never leaves this device.
 * This is a convenience lock over the already-signed-in session, not encryption.
 */
data class PrivacyPrefs(
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinLength: Int = 0,
    /** Minutes in background before re-lock; 0 = immediately on return. */
    val lockTimeoutMinutes: Int = 0,
    val biometricEnabled: Boolean = false,
    /** Privacy Mode (Phase 3): when on, amounts are masked app-wide. */
    val privacyModeEnabled: Boolean = false,
    /** Separate feature: block screenshots/recording on lock/PIN screens only. */
    val screenshotBlockEnabled: Boolean = true,
)

fun validatePin(pin: String): String? = when {
    pin.length !in 4..6 -> "PIN must be 4 to 6 digits."
    !pin.all { it.isDigit() } -> "PIN must contain digits only."
    else -> null
}

/** SHA-256 of "salt:pin", hex-encoded. Pure JVM so it is unit-testable. */
fun hashPin(pin: String, saltHex: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("$saltHex:$pin".toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun newPinSalt(): String {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
}

fun pinMatches(pin: String, saltHex: String, expectedHashHex: String): Boolean {
    if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
    val actual = hashPin(pin, saltHex).toByteArray(Charsets.US_ASCII)
    val expected = expectedHashHex.toByteArray(Charsets.US_ASCII)
    return MessageDigest.isEqual(actual, expected)
}

private object PrivacyKeys {
    val ENABLED = booleanPreferencesKey("pin_enabled")
    val HASH = stringPreferencesKey("pin_hash")
    val SALT = stringPreferencesKey("pin_salt")
    val LENGTH = intPreferencesKey("pin_length")
    val TIMEOUT = intPreferencesKey("lock_timeout_minutes")
    val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
    val PRIVACY_MODE = booleanPreferencesKey("privacy_mode_enabled")
    val SCREENSHOT_BLOCK = booleanPreferencesKey("screenshot_block_enabled")
}

class PrivacyStore(private val context: Context) {

    val preferences: Flow<PrivacyPrefs> = context.privacyDataStore.data.map { prefs ->
        PrivacyPrefs(
            pinEnabled = prefs[PrivacyKeys.ENABLED] ?: false,
            pinHash = prefs[PrivacyKeys.HASH] ?: "",
            pinSalt = prefs[PrivacyKeys.SALT] ?: "",
            pinLength = (prefs[PrivacyKeys.LENGTH] ?: 0).coerceIn(0, 6),
            lockTimeoutMinutes = (prefs[PrivacyKeys.TIMEOUT] ?: 0).coerceIn(0, 15),
            biometricEnabled = prefs[PrivacyKeys.BIOMETRIC] ?: false,
            privacyModeEnabled = prefs[PrivacyKeys.PRIVACY_MODE] ?: false,
            screenshotBlockEnabled = prefs[PrivacyKeys.SCREENSHOT_BLOCK] ?: true,
        )
    }

    suspend fun current(): PrivacyPrefs = preferences.first()

    /** Sets (or replaces) the PIN and enables the lock in one write. */
    suspend fun setPin(pin: String) {
        validatePin(pin)?.let { error(it) }
        val salt = newPinSalt()
        context.privacyDataStore.edit {
            it[PrivacyKeys.SALT] = salt
            it[PrivacyKeys.HASH] = hashPin(pin, salt)
            it[PrivacyKeys.LENGTH] = pin.length
            it[PrivacyKeys.ENABLED] = true
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = current()
        return pinMatches(pin, prefs.pinSalt, prefs.pinHash)
    }

    suspend fun setPinEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.ENABLED] = enabled }
    }

    suspend fun setLockTimeoutMinutes(minutes: Int) {
        context.privacyDataStore.edit { it[PrivacyKeys.TIMEOUT] = minutes.coerceIn(0, 15) }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.BIOMETRIC] = enabled }
    }

    suspend fun setPrivacyModeEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.PRIVACY_MODE] = enabled }
    }

    suspend fun setScreenshotBlockEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.SCREENSHOT_BLOCK] = enabled }
    }

    /** Full reset: used by the lock screen's "sign out & reset" recovery path. */
    suspend fun clearAll() {
        context.privacyDataStore.edit { it.clear() }
    }
}
