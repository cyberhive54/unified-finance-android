package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Setup sub-screen (Settings redesign): re-running first-run steps got its own
 * section (moved out of Formatting). Coming Soon for now — nothing is changed.
 */
@Composable
fun SetupScreen(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    var showDemo by remember { mutableStateOf(false) }
    val steps = listOf(
        "Welcome" to "What EZfinance keeps track of, in one screen.",
        "Modules" to "Turn Personal, Ledger and Groups on or off.",
        "Formatting" to "Currency, number and date format defaults.",
        "Done" to "Landing on Home with your first account ready.",
    )
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Re-run setup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            "Coming soon",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Walk through first-run steps again. Existing records, balances and settings are kept — this only replays the intro flow.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                steps.forEach { (title, body) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = colors.accentStrong,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                EZButton("Run setup again", { showDemo = true })
                Spacer(Modifier.height(8.dp))
                Text(
                    "Coming soon: the walkthrough isn't wired yet, so nothing changes when you tap. Your data stays exactly as it is either way.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (showDemo) {
        AlertDialog(
            onDismissRequest = { showDemo = false },
            title = { Text("Setup isn't wired yet") },
            text = {
                Text("Coming soon: the real re-run walkthrough will replay Welcome → Modules → Formatting → Done without touching your records.")
            },
            confirmButton = {
                TextButton(onClick = { showDemo = false }) { Text("Got it") }
            },
        )
    }
}
