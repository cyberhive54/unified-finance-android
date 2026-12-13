package com.ezfinance.app.ui.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.BackupPrefs
import com.ezfinance.app.data.BackupPrefsStore
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Export & Backup sub-screen (Settings redesign). Export ZIP is real (the shared
 * [ExportRepository]); auto-backup is a stored preference whose scheduling is not
 * wired yet — the copy says so instead of pretending.
 */
@Composable
fun ExportBackupScreen(
    onOpenImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupStore = remember(context) { BackupPrefsStore(context) }
    val backupPrefs by backupStore.preferences.collectAsState(BackupPrefs())
    val privacyStore = remember(context) { PrivacyStore(context) }
    val privacyPrefs by privacyStore.preferences.collectAsState(PrivacyPrefs())
    var showReAuth by remember { mutableStateOf(false) }
    val exporter = remember { ExportRepository() }
    var isExporting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingName by remember { mutableStateOf("") }
    val sound = rememberFeedbackSound()

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val bytes = pendingBytes
        if (uri != null && bytes != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Could not open the destination.")
                    }
                }.fold(
                    onSuccess = {
                        backupStore.recordBackup(Instant.now().toString(), pendingName)
                        message = "Backup saved as $pendingName."
                        error = null
                        sound(FeedbackSound.Success)
                    },
                    onFailure = {
                        error = "The backup file could not be written. Try again."
                        sound(FeedbackSound.Error)
                    },
                )
            }
        }
        pendingBytes = null
    }

    fun startExport() {
        if (isExporting) return
        isExporting = true
        error = null
        message = null
        scope.launch {
            exporter.exportZip().fold(
                onSuccess = { bytes ->
                    val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
                        .withZone(ZoneId.systemDefault()).format(Instant.now())
                    pendingName = "ezfinance-backup-$stamp.zip"
                    pendingBytes = bytes
                    isExporting = false
                    saveLauncher.launch(pendingName)
                },
                onFailure = {
                    isExporting = false
                    error = "The export could not be built. Check your connection and try again."
                    sound(FeedbackSound.Error)
                },
            )
        }
    }

    fun exportZip() {
        // Sensitive action (Phase 3): exporting requires PIN re-auth when PIN lock is on.
        if (privacyPrefs.pinEnabled) showReAuth = true else startExport()
    }

    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Export everything",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "One ZIP with personal.csv, ledger.csv, groups.csv and snapshot.json (counts + generated-at). Same exporter as Reports → Export. Amounts keep their own currencies and saved rates — nothing is converted or rewritten.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                EZButton(if (isExporting) "Building ZIP…" else "Export ZIP", ::exportZip, enabled = !isExporting)
                if (backupPrefs.lastBackupAt.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Last backup: ${backupPrefs.lastBackupName} · ${backupPrefs.lastBackupAt.take(10)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(10.dp))
                Pressable(onClick = onOpenImport) {
                    Text(
                        "Import data instead →",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        item {
            SettingsInsetCard {
                Text(
                    "Auto-backup",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Back up automatically", backupPrefs.autoBackupEnabled) {
                    scope.launch { backupStore.setAutoBackup(it, backupPrefs.autoBackupFrequency) }
                }
                EZPillRow(
                    options = listOf("weekly", "monthly"),
                    selected = backupPrefs.autoBackupFrequency,
                    onSelect = { frequency ->
                        scope.launch { backupStore.setAutoBackup(backupPrefs.autoBackupEnabled, frequency) }
                    },
                    label = { if (it == "weekly") "Weekly" else "Monthly" },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Coming soon: scheduled backups aren't wired yet. This preference is stored on this device — until then, manual Export ZIP above is the real backup path.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (showReAuth) {
        ReAuthDialog(
            store = privacyStore,
            prefs = privacyPrefs,
            onSuccess = {
                showReAuth = false
                startExport()
            },
            onDismiss = { showReAuth = false },
        )
    }
}
