package com.ezfinance.app.ui.feature.settings

import android.content.Intent
import android.provider.Settings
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
import com.ezfinance.app.data.capture.CapturePreferences
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassCard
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
            GlassCard {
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
                EZPillRow(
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
    }
}
