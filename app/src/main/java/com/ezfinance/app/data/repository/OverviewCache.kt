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

private val Context.overviewCacheDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ezfinance_overview_cache",
)

/** Phase-1 persistent snapshot cache (offline plan): instant paint on open,
 *  always revalidated in the background by the ViewModel. Keyed per user+month. */
@Serializable
data class CachedOverview(
    val fetchedAtMs: Long,
    val snapshot: OverviewSnapshot,
)

private val cacheJson = Json { ignoreUnknownKeys = true }

fun encodeCachedOverview(cached: CachedOverview): String = cacheJson.encodeToString(cached)

fun decodeCachedOverview(raw: String): CachedOverview? =
    runCatching { cacheJson.decodeFromString<CachedOverview>(raw) }.getOrNull()

fun overviewCacheKey(userId: String, monthKey: String): String = "overview:$userId:$monthKey"

class OverviewCache(private val context: Context) {

    suspend fun read(userId: String, monthKey: String): CachedOverview? {
        val raw = context.overviewCacheDataStore.data.first()[stringPreferencesKey(overviewCacheKey(userId, monthKey))]
            ?: return null
        return decodeCachedOverview(raw)
    }

    suspend fun write(userId: String, monthKey: String, snapshot: OverviewSnapshot, fetchedAtMs: Long = System.currentTimeMillis()) {
        val encoded = encodeCachedOverview(CachedOverview(fetchedAtMs, snapshot))
        context.overviewCacheDataStore.edit { it[stringPreferencesKey(overviewCacheKey(userId, monthKey))] = encoded }
    }

    suspend fun clear(userId: String, monthKey: String? = null) {
        context.overviewCacheDataStore.edit { prefs ->
            if (monthKey != null) {
                prefs.remove(stringPreferencesKey(overviewCacheKey(userId, monthKey)))
            } else {
                val prefix = "overview:$userId:"
                prefs.asMap().keys.filter { it.name.startsWith(prefix) }.forEach { prefs.remove(it) }
            }
        }
    }
}
