package com.ezfinance.app.data.capture

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.captureAppsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_capture_apps")

/** Listener gate (pure): a notification is heard only when its package is enabled. */
internal fun shouldListenToPackage(packageName: String, enabledPackages: Set<String>): Boolean =
    packageName in enabledPackages

/** Pure set update behind per-app switches and Toggle-all. */
internal fun withPackagesEnabled(
    current: Set<String>,
    packages: Set<String>,
    enabled: Boolean,
): Set<String> = if (enabled) current + packages else current - packages

/**
 * Per-app notification filter (Phase 9): which installed apps AutoCapture may hear.
 * Privacy-first default — nothing is enabled until the user toggles it in
 * Settings → AutoCapture → Advanced. Custom packages are user-added apps kept
 * listed even while switched off.
 */
class CaptureAppFilterStore(private val context: Context) {

    val enabledPackages: Flow<Set<String>> = context.captureAppsDataStore.data.map { prefs ->
        prefs[Keys.ENABLED].orEmpty()
    }

    val customPackages: Flow<Set<String>> = context.captureAppsDataStore.data.map { prefs ->
        prefs[Keys.CUSTOM].orEmpty()
    }

    suspend fun setAppEnabled(packageName: String, enabled: Boolean) {
        context.captureAppsDataStore.edit { prefs ->
            val next = withPackagesEnabled(prefs[Keys.ENABLED].orEmpty(), setOf(packageName), enabled)
            prefs[Keys.ENABLED] = next
        }
    }

    suspend fun setAppsEnabled(packageNames: Collection<String>, enabled: Boolean) {
        context.captureAppsDataStore.edit { prefs ->
            val next = withPackagesEnabled(prefs[Keys.ENABLED].orEmpty(), packageNames.toSet(), enabled)
            prefs[Keys.ENABLED] = next
        }
    }

    /** Adds any installed app to the Custom list and enables it immediately. */
    suspend fun addCustomPackage(packageName: String) {
        context.captureAppsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM] = prefs[Keys.CUSTOM].orEmpty() + packageName
            prefs[Keys.ENABLED] = prefs[Keys.ENABLED].orEmpty() + packageName
        }
    }

    suspend fun removeCustomPackage(packageName: String) {
        context.captureAppsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM] = prefs[Keys.CUSTOM].orEmpty() - packageName
            prefs[Keys.ENABLED] = prefs[Keys.ENABLED].orEmpty() - packageName
        }
    }

    private object Keys {
        val ENABLED = stringSetPreferencesKey("enabled_packages")
        val CUSTOM = stringSetPreferencesKey("custom_packages")
    }
}
