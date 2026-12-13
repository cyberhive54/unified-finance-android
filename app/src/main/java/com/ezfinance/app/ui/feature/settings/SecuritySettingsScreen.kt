package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.Pressable

/** Security sub-screen (step 35): password change, reset link, sign out, coming-soon delete. */
@Composable
fun SecuritySettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var showDeleteDemo by remember { mutableStateOf(false) }
    val sound = rememberFeedbackSound()
    LaunchedEffect(state.error, state.message) {
        if (state.error != null) sound(FeedbackSound.Error)
        if (state.message != null) sound(FeedbackSound.Success)
    }
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Change your password, or sign out of this device. Signing out clears the Munim key on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                EZField("Current password", state.currentPassword, viewModel::onCurrentPasswordChange, password = true)
                EZField("New password", state.newPassword, viewModel::onNewPasswordChange, password = true)
                EZField("Confirm password", state.confirmPassword, viewModel::onConfirmPasswordChange, password = true)
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
                state.message?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
                EZButton("Change password", viewModel::changePassword, enabled = !state.isSaving)
                Spacer(Modifier.height(10.dp))
                Pressable(onClick = viewModel::requestResetLink) {
                    Text(
                        "Request a reset link",
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        item {
            SettingsSignOutRow(onClick = viewModel::signOut)
        }
        item {
            SettingsInsetCard {
                Text(
                    "Delete account",
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Coming soon: account deletion isn't wired yet. Export a backup first (Settings → Export & Backup) — the real flow will need a server-side process and confirmation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Pressable(onClick = { showDeleteDemo = true }) {
                    Text(
                        "Delete account (coming soon)",
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
    if (showDeleteDemo) {
        AlertDialog(
            onDismissRequest = { showDeleteDemo = false },
            title = { Text("Account deletion isn't wired yet") },
            text = {
                Text("Coming soon: no data was touched. Real account deletion needs a server-side flow (export prompt, identity check, then erasure) before it can ship.")
            },
            confirmButton = {
                TextButton(onClick = { showDeleteDemo = false }) { Text("Got it") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDemo = false }) { Text("Cancel") }
            },
        )
    }
}
