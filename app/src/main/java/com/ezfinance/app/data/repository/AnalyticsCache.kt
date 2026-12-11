package com.ezfinance.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.analyticsCacheDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ezfinance_analytics_cache",
)

/** Phase-1 persistent snapshot cache for Analytics (same pattern as Overview):
 *  instant paint on open, always revalidated in the background. */
@Serializable
data class CachedAnalytics(
    val fetchedAtMs: Long,
    val result: AnalyticsCompactResult,
)

private val cacheJson = Json { ignoreUnknownKeys = true }

fun encodeCachedAnalytics(cached: CachedAnalytics): String = cacheJson.encodeToString(cached)

fun decodeCachedAnalytics(raw: String): CachedAnalytics? =
    runCatching { cacheJson.decodeFromString<CachedAnalytics>(raw) }.getOrNull()

fun analyticsCacheKey(userId: String, monthKey: String, currency: String): String =
    "analytics:$userId:$monthKey:${currency.uppercase()}"

class AnalyticsCache(private val context: Context) {

    suspend fun read(userId: String, monthKey: String, currency: String): CachedAnalytics? {
        val raw = context.analyticsCacheDataStore.data.first()[stringPreferencesKey(analyticsCacheKey(userId, monthKey, currency))]
            ?: return null
        return decodeCachedAnalytics(raw)
    }

    suspend fun write(userId: String, monthKey: String, currency: String, result: AnalyticsCompactResult, fetchedAtMs: Long = System.currentTimeMillis()) {
        val encoded = encodeCachedAnalytics(CachedAnalytics(fetchedAtMs, result))
        context.analyticsCacheDataStore.edit {
            it[stringPreferencesKey(analyticsCacheKey(userId, monthKey, currency))] = encoded
        }
    }
}
