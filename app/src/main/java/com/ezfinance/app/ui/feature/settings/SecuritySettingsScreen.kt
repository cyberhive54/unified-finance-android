package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.common.Pressable

/** Security sub-screen (step 35): password change, reset link, sign out. */
@Composable
fun SecuritySettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    SettingsList(modifier) {
        item {
            GlassCard {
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
    }
}
