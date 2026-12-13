package com.ezfinance.app.data.capture

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.captureDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_capture")

/**
 * Persisted SMS-backfill run (foreground-service scan). The run state + exact
 * per-SMS cursor live here so a killed scan resumes from the last processed
 * message instead of a chunk boundary, and the Inbox modal / banner / status
 * notification all read the same truth.
 */
data class BackfillRunState(
    /** idle | running | paused | interrupted | done | failed | cancelled */
    val status: String = "idle",
    val rangeStartMs: Long = 0L,
    val rangeEndMs: Long = 0L,
    val totalCount: Int = 0,
    val scannedCount: Int = 0,
    val eligibleCount: Int = 0,
    val foundCount: Int = 0,
    val mergedCount: Int = 0,
    val duplicateCount: Int = 0,
    val skippedNonBankCount: Int = 0,
    val skippedNotPaymentCount: Int = 0,
    val failedCount: Int = 0,
    /** Exact resume cursor: last processed SMS (date ms, row _id). */
    val cursorMs: Long = 0L,
    val cursorSmsId: Long = 0L,
    val lastMerchant: String? = null,
    val lastCategory: String? = null,
    val updatedAtMs: Long = 0L,
) {
    /** Run can be resumed/continued (paused, interrupted, stale-running, failed mid-way). */
    val isResumable: Boolean
        get() = status in RESUMABLE_STATUSES && rangeEndMs > 0L

    val percent: Int
        get() = if (status == "done" || totalCount <= 0) {
            if (status == "done") 100 else 0
        } else {
            (scannedCount * 100 / totalCount).coerceIn(0, 100)
        }

    val fraction: Float
        get() = percent / 100f

    companion object {
        val RESUMABLE_STATUSES = setOf("running", "paused", "interrupted", "failed")
    }
}

data class CapturePreferences(
    val smsBackfillEnabled: Boolean = false,
    val liveSmsEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    /** Resume cursor for chunked backfill (epoch ms); 0 = never scanned. */
    val lastBackfillMs: Long = 0L,
    /** Backfill range in days; 0 = all history. */
    val backfillRangeDays: Int = 90,
    val backfill: BackfillRunState = BackfillRunState(),
)

/** Per-source AutoCapture toggles; each source degrades independently (plan §3.1). */
class CapturePrefs(private val context: Context) {
    private object Keys {
        val SMS_BACKFILL = booleanPreferencesKey("sms_backfill_enabled")
        val LIVE_SMS = booleanPreferencesKey("live_sms_enabled")
        val NOTIF_LISTENER = booleanPreferencesKey("notif_listener_enabled")
        val LAST_BACKFILL_MS = longPreferencesKey("last_backfill_ms")
        val BACKFILL_RANGE_DAYS = intPreferencesKey("backfill_range_days")
        val BF_STATUS = stringPreferencesKey("bf_status")
        val BF_RANGE_START = longPreferencesKey("bf_range_start")
        val BF_RANGE_END = longPreferencesKey("bf_range_end")
        val BF_TOTAL = intPreferencesKey("bf_total")
        val BF_SCANNED = intPreferencesKey("bf_scanned")
        val BF_ELIGIBLE = intPreferencesKey("bf_eligible")
        val BF_FOUND = intPreferencesKey("bf_found")
        val BF_MERGED = intPreferencesKey("bf_merged")
        val BF_DUPLICATES = intPreferencesKey("bf_duplicates")
        val BF_SKIP_NONBANK = intPreferencesKey("bf_skip_nonbank")
        val BF_SKIP_NOTPAYMENT = intPreferencesKey("bf_skip_notpayment")
        val BF_FAILED = intPreferencesKey("bf_failed")
        val BF_CURSOR_MS = longPreferencesKey("bf_cursor_ms")
        val BF_CURSOR_ID = longPreferencesKey("bf_cursor_id")
        val BF_LAST_MERCHANT = stringPreferencesKey("bf_last_merchant")
        val BF_LAST_CATEGORY = stringPreferencesKey("bf_last_category")
        val BF_UPDATED_AT = longPreferencesKey("bf_updated_at")
    }

    val preferences: Flow<CapturePreferences> = context.captureDataStore.data.map { prefs ->
        CapturePreferences(
            smsBackfillEnabled = prefs[Keys.SMS_BACKFILL] ?: false,
            liveSmsEnabled = prefs[Keys.LIVE_SMS] ?: false,
            notificationListenerEnabled = prefs[Keys.NOTIF_LISTENER] ?: false,
            lastBackfillMs = prefs[Keys.LAST_BACKFILL_MS] ?: 0L,
            backfillRangeDays = prefs[Keys.BACKFILL_RANGE_DAYS] ?: 90,
            backfill = BackfillRunState(
                status = prefs[Keys.BF_STATUS] ?: "idle",
                rangeStartMs = prefs[Keys.BF_RANGE_START] ?: 0L,
                rangeEndMs = prefs[Keys.BF_RANGE_END] ?: 0L,
                totalCount = prefs[Keys.BF_TOTAL] ?: 0,
                scannedCount = prefs[Keys.BF_SCANNED] ?: 0,
                eligibleCount = prefs[Keys.BF_ELIGIBLE] ?: 0,
                foundCount = prefs[Keys.BF_FOUND] ?: 0,
                mergedCount = prefs[Keys.BF_MERGED] ?: 0,
                duplicateCount = prefs[Keys.BF_DUPLICATES] ?: 0,
                skippedNonBankCount = prefs[Keys.BF_SKIP_NONBANK] ?: 0,
                skippedNotPaymentCount = prefs[Keys.BF_SKIP_NOTPAYMENT] ?: 0,
                failedCount = prefs[Keys.BF_FAILED] ?: 0,
                cursorMs = prefs[Keys.BF_CURSOR_MS] ?: 0L,
                cursorSmsId = prefs[Keys.BF_CURSOR_ID] ?: 0L,
                lastMerchant = prefs[Keys.BF_LAST_MERCHANT],
                lastCategory = prefs[Keys.BF_LAST_CATEGORY],
                updatedAtMs = prefs[Keys.BF_UPDATED_AT] ?: 0L,
            ),
        )
    }

    suspend fun setSmsBackfillEnabled(enabled: Boolean) = edit { it[Keys.SMS_BACKFILL] = enabled }
    suspend fun setLiveSmsEnabled(enabled: Boolean) = edit { it[Keys.LIVE_SMS] = enabled }
    suspend fun setNotificationListenerEnabled(enabled: Boolean) = edit { it[Keys.NOTIF_LISTENER] = enabled }
    suspend fun setLastBackfillMs(ms: Long) = edit { it[Keys.LAST_BACKFILL_MS] = ms }
    suspend fun setBackfillRangeDays(days: Int) = edit { it[Keys.BACKFILL_RANGE_DAYS] = days }

    /** Atomically persist one backfill-run snapshot (engine calls this per batch). */
    suspend fun saveBackfill(state: BackfillRunState) = edit { prefs ->
        prefs[Keys.BF_STATUS] = state.status
        prefs[Keys.BF_RANGE_START] = state.rangeStartMs
        prefs[Keys.BF_RANGE_END] = state.rangeEndMs
        prefs[Keys.BF_TOTAL] = state.totalCount
        prefs[Keys.BF_SCANNED] = state.scannedCount
        prefs[Keys.BF_ELIGIBLE] = state.eligibleCount
        prefs[Keys.BF_FOUND] = state.foundCount
        prefs[Keys.BF_MERGED] = state.mergedCount
        prefs[Keys.BF_DUPLICATES] = state.duplicateCount
        prefs[Keys.BF_SKIP_NONBANK] = state.skippedNonBankCount
        prefs[Keys.BF_SKIP_NOTPAYMENT] = state.skippedNotPaymentCount
        prefs[Keys.BF_FAILED] = state.failedCount
        prefs[Keys.BF_CURSOR_MS] = state.cursorMs
        prefs[Keys.BF_CURSOR_ID] = state.cursorSmsId
        if (state.lastMerchant != null) prefs[Keys.BF_LAST_MERCHANT] = state.lastMerchant
        else prefs.remove(Keys.BF_LAST_MERCHANT)
        if (state.lastCategory != null) prefs[Keys.BF_LAST_CATEGORY] = state.lastCategory
        else prefs.remove(Keys.BF_LAST_CATEGORY)
        prefs[Keys.BF_UPDATED_AT] = state.updatedAtMs
    }

    /** Abandon a run (user Cancel): counters/cursor cleared, watermark untouched. */
    suspend fun clearBackfill() = saveBackfill(BackfillRunState(updatedAtMs = System.currentTimeMillis()))

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.captureDataStore.edit(block)
    }
}
