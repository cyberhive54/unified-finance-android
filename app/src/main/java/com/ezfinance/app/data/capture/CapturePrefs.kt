package com.ezfinance.app.data.capture

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.captureDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_capture")

data class CapturePreferences(
    val smsBackfillEnabled: Boolean = false,
    val liveSmsEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
)

/** Per-source AutoCapture toggles; each source degrades independently (plan §3.1). */
class CapturePrefs(private val context: Context) {
    private object Keys {
        val SMS_BACKFILL = booleanPreferencesKey("sms_backfill_enabled")
        val LIVE_SMS = booleanPreferencesKey("live_sms_enabled")
        val NOTIF_LISTENER = booleanPreferencesKey("notif_listener_enabled")
    }

    val preferences: Flow<CapturePreferences> = context.captureDataStore.data.map { prefs ->
        CapturePreferences(
            smsBackfillEnabled = prefs[Keys.SMS_BACKFILL] ?: false,
            liveSmsEnabled = prefs[Keys.LIVE_SMS] ?: false,
            notificationListenerEnabled = prefs[Keys.NOTIF_LISTENER] ?: false,
        )
    }

    suspend fun setSmsBackfillEnabled(enabled: Boolean) = edit { it[Keys.SMS_BACKFILL] = enabled }
    suspend fun setLiveSmsEnabled(enabled: Boolean) = edit { it[Keys.LIVE_SMS] = enabled }
    suspend fun setNotificationListenerEnabled(enabled: Boolean) = edit { it[Keys.NOTIF_LISTENER] = enabled }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.captureDataStore.edit(block)
    }
}
