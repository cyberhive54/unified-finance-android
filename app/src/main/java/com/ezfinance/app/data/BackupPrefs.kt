package com.ezfinance.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.backupDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_backup")

/** Export & Backup bookkeeping (Settings redesign): device-local only. */
data class BackupPrefs(
    /** Stored preference; scheduled auto-backups are not wired yet (see screen copy). */
    val autoBackupEnabled: Boolean = false,
    val autoBackupFrequency: String = "weekly",
    val lastBackupAt: String = "",
    val lastBackupName: String = "",
)

private object BackupKeys {
    val AUTO_ENABLED = booleanPreferencesKey("auto_backup_enabled")
    val AUTO_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
    val LAST_AT = stringPreferencesKey("last_backup_at")
    val LAST_NAME = stringPreferencesKey("last_backup_name")
}

class BackupPrefsStore(private val context: Context) {

    val preferences: Flow<BackupPrefs> = context.backupDataStore.data.map { prefs ->
        BackupPrefs(
            autoBackupEnabled = prefs[BackupKeys.AUTO_ENABLED] ?: false,
            autoBackupFrequency = prefs[BackupKeys.AUTO_FREQUENCY] ?: "weekly",
            lastBackupAt = prefs[BackupKeys.LAST_AT] ?: "",
            lastBackupName = prefs[BackupKeys.LAST_NAME] ?: "",
        )
    }

    suspend fun setAutoBackup(enabled: Boolean, frequency: String) {
        context.backupDataStore.edit {
            it[BackupKeys.AUTO_ENABLED] = enabled
            it[BackupKeys.AUTO_FREQUENCY] = frequency
        }
    }

    suspend fun recordBackup(atIso: String, fileName: String) {
        context.backupDataStore.edit {
            it[BackupKeys.LAST_AT] = atIso
            it[BackupKeys.LAST_NAME] = fileName
        }
    }
}
