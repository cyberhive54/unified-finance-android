package com.ezfinance.app.ui.feature.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.theme.LocalAppColors

/** How a permission is granted: runtime prompt, special system access, or always-on normal. */
internal enum class PermKind { RUNTIME, SPECIAL, NORMAL }

/** Display status for one permission row. */
internal enum class PermStatus { GRANTED, DENIED, NOT_ASKED, PERMANENTLY_DENIED, ON, OFF }

internal fun permStatusLabel(status: PermStatus): String = when (status) {
    PermStatus.GRANTED -> "Granted"
    PermStatus.DENIED -> "Denied"
    PermStatus.NOT_ASKED -> "Not asked yet"
    PermStatus.PERMANENTLY_DENIED -> "Permanently denied"
    PermStatus.ON -> "On"
    PermStatus.OFF -> "Off"
}

/** Manifest protection labelling (base level only; privileged/signature flags masked off). */
internal fun protectionLabel(level: Int): String = when (level and 0xF) {
    1 -> "Runtime"
    0 -> "Normal"
    2 -> "Signature"
    else -> "Other"
}

internal fun permissionShortName(permission: String): String =
    permission.substringAfterLast('.').replace('_', ' ').lowercase()
        .replaceFirstChar { it.uppercase() }

internal enum class ManageAction { NONE, APP_SETTINGS, NOTIFICATION_LISTENER_SETTINGS, INSTALL_UNKNOWN_APPS_SETTINGS }

/**
 * One managed permission (Runtime & Access tab). Catalogue is audit-driven:
 * SMS pair as one entry, microphone, notifications, notification-listener special
 * access and biometric availability — the permissions this app actually asks for.
 */
internal data class PermissionEntry(
    val id: String,
    val label: String,
    val kind: PermKind,
    val group: String,
    val why: String,
    val ifOff: String,
    val runtimePermissions: List<String> = emptyList(),
    val manageAction: ManageAction = ManageAction.NONE,
)

internal val PERMISSION_CATALOGUE: List<PermissionEntry> = listOf(
    PermissionEntry(
        id = "sms",
        label = "SMS messages",
        kind = PermKind.RUNTIME,
        group = "Messages & capture",
        why = "Scan your inbox for bank/UPI payment SMS and detect new payment SMS live.",
        ifOff = "SMS inbox scan and live detection stay off. Notification capture still works on its own.",
        runtimePermissions = listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS),
        manageAction = ManageAction.APP_SETTINGS,
    ),
    PermissionEntry(
        id = "notification-access",
        label = "Notification access",
        kind = PermKind.SPECIAL,
        group = "Messages & capture",
        why = "Hear bank/UPI/card app notifications on this device and suggest transactions in Inbox.",
        ifOff = "App notification detection captures nothing. SMS paths are unaffected.",
        manageAction = ManageAction.NOTIFICATION_LISTENER_SETTINGS,
    ),
    PermissionEntry(
        id = "notifications",
        label = "Notifications",
        kind = PermKind.RUNTIME,
        group = "Messages & capture",
        why = "Show the SMS backfill progress notification while a scan runs.",
        ifOff = "Scans still run, but progress is only visible inside the app.",
        runtimePermissions = listOf(Manifest.permission.POST_NOTIFICATIONS),
        manageAction = ManageAction.APP_SETTINGS,
    ),
    PermissionEntry(
        id = "microphone",
        label = "Microphone",
        kind = PermKind.RUNTIME,
        group = "Voice & security",
        why = "Dictate transactions, scan notes and Munim messages by voice.",
        ifOff = "Voice typing is unavailable. Typing and pickers still work.",
        runtimePermissions = listOf(Manifest.permission.RECORD_AUDIO),
        manageAction = ManageAction.APP_SETTINGS,
    ),
    PermissionEntry(
        id = "biometric",
        label = "Fingerprint unlock",
        kind = PermKind.SPECIAL,
        group = "Voice & security",
        why = "Unlock the PIN lock with your fingerprint when it is enabled in Privacy & Lock.",
        ifOff = "PIN entry is the only way to unlock.",
        manageAction = ManageAction.APP_SETTINGS,
    ),
    PermissionEntry(
        id = "install-apps",
        label = "Install updates",
        kind = PermKind.SPECIAL,
        group = "Updates",
        why = "Install verified app updates downloaded inside EZfinance (signature and hash checked first).",
        ifOff = "Updates can be downloaded, but the system installer stays blocked until installs from EZfinance are allowed.",
        manageAction = ManageAction.INSTALL_UNKNOWN_APPS_SETTINGS,
    ),
)

private fun askedPrefs(context: Context) =
    context.getSharedPreferences("ezfinance_permissions", Context.MODE_PRIVATE)

internal fun permissionGranted(context: Context, permission: String): Boolean {
    // POST_NOTIFICATIONS does not exist below API 33; the system treats it as granted there.
    if (permission == Manifest.permission.POST_NOTIFICATIONS && Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

internal fun runtimePermStatus(context: Context, activity: Activity?, permission: String): PermStatus {
    if (permissionGranted(context, permission)) return PermStatus.GRANTED
    val rationale = activity?.let {
        it.shouldShowRequestPermissionRationale(permission)
    } ?: false
    if (rationale) return PermStatus.DENIED
    // Rationale is also false before the first ask; our asked-flag distinguishes
    // "never asked here" from permanent denial after a request from this screen.
    val asked = askedPrefs(context).getBoolean(permission, false)
    return if (asked) PermStatus.PERMANENTLY_DENIED else PermStatus.NOT_ASKED
}

internal fun notificationListenerEnabled(context: Context): Boolean = runCatching {
    // No public constant exists for this key; the secure setting name is the literal.
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners",
    ).orEmpty()
    enabled.split(':').any { it.startsWith(context.packageName + "/") }
}.getOrDefault(false)

internal fun entryStatus(context: Context, activity: Activity?, entry: PermissionEntry): PermStatus =
    when (entry.kind) {
        PermKind.RUNTIME -> {
            val statuses = entry.runtimePermissions.map { runtimePermStatus(context, activity, it) }
            when {
                statuses.all { it == PermStatus.GRANTED } -> PermStatus.GRANTED
                statuses.any { it == PermStatus.DENIED } -> PermStatus.DENIED
                statuses.any { it == PermStatus.PERMANENTLY_DENIED } -> PermStatus.PERMANENTLY_DENIED
                else -> PermStatus.NOT_ASKED
            }
        }
        PermKind.SPECIAL -> when (entry.id) {
            "notification-access" ->
                if (notificationListenerEnabled(context)) PermStatus.ON else PermStatus.OFF
            "biometric" ->
                if (biometricAvailable(context)) PermStatus.ON else PermStatus.OFF
            "install-apps" ->
                if (context.packageManager.canRequestPackageInstalls()) PermStatus.ON else PermStatus.OFF
            else -> PermStatus.OFF
        }
        PermKind.NORMAL -> PermStatus.ON
    }

/** Main-list subtitle: how many managed permissions are currently active on this device. */
internal fun permissionSummary(context: Context): String {
    val active = PERMISSION_CATALOGUE.count { entry ->
        when (entryStatus(context, null, entry)) {
            PermStatus.GRANTED, PermStatus.ON -> true
            else -> false
        }
    }
    return "$active of ${PERMISSION_CATALOGUE.size} active on this device"
}

internal fun manageIntent(context: Context, action: ManageAction): Intent = when (action) {
    ManageAction.NOTIFICATION_LISTENER_SETTINGS ->
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    ManageAction.INSTALL_UNKNOWN_APPS_SETTINGS ->
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )
    else -> Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
}

/** One dynamic Manifest-tab row, derived from the merged manifest at runtime. */
internal data class ManifestPermRow(
    val permission: String,
    val shortName: String,
    val protection: String,
    val granted: Boolean,
)

internal fun manifestPermissionRows(context: Context): List<ManifestPermRow> {
    val pm = context.packageManager
    val info = runCatching {
        pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    }.getOrNull() ?: return emptyList()
    val perms = info.requestedPermissions ?: return emptyList()
    return perms.map { perm ->
        val level = runCatching { pm.getPermissionInfo(perm, 0).protectionLevel }.getOrDefault(-1)
        ManifestPermRow(
            permission = perm,
            shortName = permissionShortName(perm),
            protection = protectionLabel(level),
            granted = permissionGranted(context, perm),
        )
    }.sortedBy { it.shortName.lowercase() }
}

/** Permissions sub-screen (Phase 5): Runtime & Access managed list + Manifest inventory. */
@Composable
fun PermissionsSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as? Activity
    var tab by remember { mutableStateOf("runtime") }
    var refreshKey by remember { mutableIntStateOf(0) }
    var rationaleEntry by remember { mutableStateOf<PermissionEntry?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val requestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshKey++ }
    // Untouched read: statuses recompute whenever refreshKey changes.
    val refreshSnapshot = refreshKey

    SettingsList(modifier) {
        item {
            EZSegmentedSelector(
                options = listOf("runtime", "manifest"),
                selected = tab,
                onSelect = { tab = it },
                label = { if (it == "runtime") "Runtime & Access" else "Manifest" },
            )
        }
        if (tab == "runtime") {
            val groups = PERMISSION_CATALOGUE.map { it.group }.distinct()
            groups.forEach { group ->
                item(key = "label-$group") { SettingsGroupLabel(group) }
                item(key = "group-$group") {
                    SettingsCardGroup {
                        var first = true
                        PERMISSION_CATALOGUE.filter { it.group == group }.forEach { entry ->
                            if (!first) SettingsDivider()
                            first = false
                            PermissionRow(
                                entry = entry,
                                status = entryStatus(context, activity, entry),
                                onRequest = { rationaleEntry = entry },
                                onManage = {
                                    runCatching {
                                        context.startActivity(manageIntent(context, entry.manageAction))
                                    }.onFailure {
                                        runCatching {
                                            context.startActivity(
                                                manageIntent(context, ManageAction.APP_SETTINGS),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            item {
                SettingsFootnote(
                    "Requests from this screen only happen after the explanation above. " +
                        "Returning from system settings refreshes every status.",
                )
            }
        } else {
            item(key = "label-manifest") { SettingsGroupLabel("Declared permissions") }
            item(key = "manifest-list") {
                val rows = remember(refreshSnapshot) { manifestPermissionRows(context) }
                if (rows.isEmpty()) {
                    Text(
                        "No permissions declared.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    SettingsCardGroup {
                        rows.forEachIndexed { index, row ->
                            if (index > 0) SettingsDivider()
                            SettingsNavRow(
                                title = row.shortName,
                                subtitle = row.permission,
                                tile = { SettingsTextTile(profileInitials(row.shortName)) },
                                chipText = if (row.granted) row.protection else "${row.protection} · Not granted",
                                onClick = null,
                            )
                        }
                    }
                }
            }
            item {
                SettingsFootnote(
                    "This is the merged manifest, including permissions contributed by libraries. " +
                        "Use the Runtime & Access tab to manage the ones you control.",
                )
            }
        }
    }

    rationaleEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { rationaleEntry = null },
            title = { Text(entry.label) },
            text = {
                Column {
                    Text(
                        entry.why,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Without it: ${entry.ifOff}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    askedPrefs(context).edit {
                        entry.runtimePermissions.forEach { perm -> putBoolean(perm, true) }
                    }
                    requestLauncher.launch(entry.runtimePermissions.toTypedArray())
                    rationaleEntry = null
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { rationaleEntry = null }) { Text("Not now") }
            },
        )
    }
}

@Composable
private fun PermissionRow(
    entry: PermissionEntry,
    status: PermStatus,
    onRequest: () -> Unit,
    onManage: () -> Unit,
) {
    val active = status == PermStatus.GRANTED || status == PermStatus.ON
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            SettingsTextTile(profileInitials(entry.label))
            Spacer(Modifier.width(12.dp))
            Text(
                entry.label,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusChip(status)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            entry.why,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 52.dp),
        )
        Text(
            "Without it: ${entry.ifOff}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 52.dp, top = 2.dp),
        )
        val showRequest = entry.kind == PermKind.RUNTIME && !active
        if (showRequest || entry.manageAction != ManageAction.NONE) {
            Row(Modifier.padding(start = 52.dp, top = 4.dp)) {
                if (showRequest) {
                    TextButton(onClick = onRequest) { Text("Request") }
                }
                if (entry.manageAction != ManageAction.NONE) {
                    TextButton(onClick = onManage) { Text("Manage") }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: PermStatus) {
    val active = status == PermStatus.GRANTED || status == PermStatus.ON
    val colors = LocalAppColors.current
    val (bg, fg) = when {
        active -> colors.accentSoft to colors.accentStrong
        status == PermStatus.PERMANENTLY_DENIED ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(permStatusLabel(status), style = MaterialTheme.typography.labelSmall, color = fg)
    }
}
