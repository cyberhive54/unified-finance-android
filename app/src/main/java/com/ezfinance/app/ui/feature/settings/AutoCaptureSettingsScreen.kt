package com.ezfinance.app.ui.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.capture.CURATED_FINANCE_APPS
import com.ezfinance.app.data.capture.CaptureAppFilterStore
import com.ezfinance.app.data.capture.CapturePreferences
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.data.capture.FINANCE_APP_GROUPS
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSegmentedSelector
import kotlinx.coroutines.launch

/** AutoCapture sub-screen (step 35): body moved verbatim from the old list. */
@Composable
fun AutoCaptureSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { CapturePrefs(context) }
    val state by prefs.preferences.collectAsState(CapturePreferences())
    val scope = rememberCoroutineScope()
    var permissionNote by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionNote = if (result.values.any { it }) {
            "SMS permission granted. Turn on the toggles below, then scan from Inbox."
        } else {
            "SMS permission denied — notification capture still works on its own."
        }
    }
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Detected payments from SMS and bank/UPI notifications appear in Inbox for your review — nothing is posted automatically. Parsing happens only on this device, and message text is deleted once you add or dismiss an item.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("SMS inbox scan", state.smsBackfillEnabled) {
                    scope.launch { prefs.setSmsBackfillEnabled(it) }
                }
                ToggleRow("Live SMS detection", state.liveSmsEnabled) {
                    scope.launch { prefs.setLiveSmsEnabled(it) }
                }
                ToggleRow("App notification detection", state.notificationListenerEnabled) {
                    scope.launch { prefs.setNotificationListenerEnabled(it) }
                }
                Spacer(Modifier.height(8.dp))
                Text("SMS scan range", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Older SMS are scanned in resumable chunks — only bank/UPI/wallet senders are parsed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                EZSegmentedSelector(
                    options = listOf(90, 365, 0),
                    selected = state.backfillRangeDays,
                    onSelect = { days -> scope.launch { prefs.setBackfillRangeDays(days) } },
                    label = { days -> if (days == 0) "All history" else if (days == 365) "1 year" else "90 days" },
                )
                Spacer(Modifier.height(4.dp))
                EZButton(
                    "Grant SMS permission",
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                android.Manifest.permission.READ_SMS,
                                android.Manifest.permission.RECEIVE_SMS,
                            ),
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                EZButton(
                    "Allow notification access",
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
                permissionNote?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SettingsGroupLabel("Advanced · Notification apps") }
        item {
            NotificationAppsAdvancedCard(masterOn = state.notificationListenerEnabled)
        }
    }
}

private fun isAppInstalled(context: android.content.Context, packageName: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

private fun installedAppLabel(
    context: android.content.Context,
    packageName: String,
    fallback: String,
): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(fallback)

private data class PickerApp(val packageName: String, val label: String)

private fun launchableApps(context: android.content.Context): List<PickerApp> {
    val pm = context.packageManager
    return pm.getInstalledApplications(0)
        .filter { it.packageName != context.packageName && pm.getLaunchIntentForPackage(it.packageName) != null }
        .map { app ->
            PickerApp(
                packageName = app.packageName,
                label = runCatching { pm.getApplicationLabel(app).toString() }
                    .getOrDefault(app.packageName),
            )
        }
        .sortedBy { it.label.lowercase() }
}

/**
 * Phase 9 Advanced section: only enabled apps are ever heard by the listener.
 * Curated finance apps appear only when installed; any installed app can be added.
 */
@Composable
private fun NotificationAppsAdvancedCard(masterOn: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filterStore = remember(context) { CaptureAppFilterStore(context) }
    val enabled by filterStore.enabledPackages.collectAsState(initial = emptySet())
    val custom by filterStore.customPackages.collectAsState(initial = emptySet())
    var showPicker by remember { mutableStateOf(false) }
    val installedCurated = remember(context) {
        CURATED_FINANCE_APPS.filter { isAppInstalled(context, it.packageName) }
    }
    val listenerOn = remember(context) { notificationListenerEnabled(context) }

    SettingsInsetCard(modifier) {
        Text(
            "Notification apps",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (listenerOn) {
                "Notification access is on. Only the apps enabled below are heard — everything else is ignored."
            } else {
                "Notification access is off. Allow it above, then enable the apps to hear below."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!masterOn) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Turn on App notification detection above to start hearing these apps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (installedCurated.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row {
                TextButton(
                    onClick = {
                        scope.launch {
                            filterStore.setAppsEnabled(installedCurated.map { it.packageName }, true)
                        }
                    },
                ) { Text("Turn on all fitted") }
                TextButton(
                    onClick = {
                        scope.launch {
                            filterStore.setAppsEnabled(installedCurated.map { it.packageName }, false)
                        }
                    },
                ) { Text("Turn off all") }
            }
        }
        FINANCE_APP_GROUPS.forEach { group ->
            val apps = installedCurated.filter { it.group == group }
            if (apps.isNotEmpty()) {
                val pkgs = apps.map { it.packageName }
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    label = group,
                    checked = pkgs.all { it in enabled },
                    subtitle = "${apps.count { it.packageName in enabled }} of ${apps.size} on",
                ) { on -> scope.launch { filterStore.setAppsEnabled(pkgs, on) } }
                apps.forEach { app ->
                    ToggleRow(
                        label = installedAppLabel(context, app.packageName, app.fallbackLabel),
                        checked = app.packageName in enabled,
                        subtitle = app.packageName,
                    ) { on -> scope.launch { filterStore.setAppEnabled(app.packageName, on) } }
                }
            }
        }
        if (custom.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Custom",
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            custom.sorted().forEach { pkg ->
                ToggleRow(
                    label = installedAppLabel(context, pkg, pkg),
                    checked = pkg in enabled,
                    subtitle = pkg,
                ) { on -> scope.launch { filterStore.setAppEnabled(pkg, on) } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                    TextButton(onClick = { scope.launch { filterStore.removeCustomPackage(pkg) } }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { showPicker = true }) { Text("Add from installed apps") }
        Text(
            "Any installed app can be added. Apps you don't enable are never listened to.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showPicker) {
        AddAppPickerDialog(
            onDismiss = { showPicker = false },
            onAdd = { pkg ->
                scope.launch { filterStore.addCustomPackage(pkg) }
                showPicker = false
            },
        )
    }
}

@Composable
private fun AddAppPickerDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps = remember(context) { launchableApps(context) }
    val filtered = remember(query, apps) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) apps else apps.filter {
            it.label.lowercase().contains(needle) || it.packageName.lowercase().contains(needle)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add an app") },
        text = {
            Column {
                EZField("Search apps", query, { query = it })
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(340.dp).fillMaxWidth()) {
                    items(filtered) { app ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onAdd(app.packageName) }
                                .padding(vertical = 10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        dismissButton = {},
    )
}
