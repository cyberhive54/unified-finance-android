package com.ezfinance.app.ui.feature.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.ezfinance.app.ui.common.GlassCard

/** Notifications sub-screen (step 35): toggles sync to the DB settings row. */
@Composable
fun NotificationsSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    SettingsList(modifier) {
        item {
            GlassCard {
                Text(
                    "Which activity shows up in Review (Inbox). Synced to your account like web.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ToggleRow("Expenses", state.notifications.expenses) { viewModel.setNotification("expenses", it) }
                ToggleRow("Settlements", state.notifications.settlements) { viewModel.setNotification("settlements", it) }
                ToggleRow("Comments", state.notifications.comments) { viewModel.setNotification("comments", it) }
                ToggleRow("Members", state.notifications.members) { viewModel.setNotification("members", it) }
                ToggleRow("Other", state.notifications.other) { viewModel.setNotification("other", it) }
            }
        }
    }
}
