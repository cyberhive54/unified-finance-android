package com.ezfinance.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.feature.reports.ReportsSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.reportsCacheDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ezfinance_reports_cache",
)

/** Phase-1 persistent snapshot cache for Reports (same pattern as Overview):
 *  instant paint on open, always revalidated in the background. */
@Serializable
data class CachedReports(
    val fetchedAtMs: Long,
    val snapshot: ReportsSnapshot,
)

private val cacheJson = Json { ignoreUnknownKeys = true }

fun encodeCachedReports(cached: CachedReports): String = cacheJson.encodeToString(cached)

fun decodeCachedReports(raw: String): CachedReports? =
    runCatching { cacheJson.decodeFromString<CachedReports>(raw) }.getOrNull()

fun reportsCacheKey(
    userId: String,
    preset: DatePreset,
    customFrom: String?,
    customTo: String?,
    currency: String,
): String = "reports:$userId:$preset:${customFrom ?: "-"}:${customTo ?: "-"}:${currency.uppercase()}"

class ReportsCache(private val context: Context) {

    suspend fun read(
        userId: String,
        preset: DatePreset,
        customFrom: String?,
        customTo: String?,
        currency: String,
    ): CachedReports? {
        val raw = context.reportsCacheDataStore.data.first()[
            stringPreferencesKey(reportsCacheKey(userId, preset, customFrom, customTo, currency))
        ] ?: return null
        return decodeCachedReports(raw)
    }

    suspend fun write(
        userId: String,
        preset: DatePreset,
        customFrom: String?,
        customTo: String?,
        currency: String,
        snapshot: ReportsSnapshot,
        fetchedAtMs: Long = System.currentTimeMillis(),
    ) {
        val key = reportsCacheKey(userId, preset, customFrom, customTo, currency)
        val encoded = encodeCachedReports(CachedReports(fetchedAtMs, snapshot))
        context.reportsCacheDataStore.edit { it[stringPreferencesKey(key)] = encoded }
    }
}
