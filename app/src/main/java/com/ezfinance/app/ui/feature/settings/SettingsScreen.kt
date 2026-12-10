package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onChange)
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    LazyColumn(
        modifier.fillMaxSize().padding(16.dp),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {

        item {
            GlassCard {
                Text("Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Palette.entries.forEach { palette ->
                        Column(
                            Modifier.clickable { viewModel.setPalette(palette) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val selected = state.theme.palette == palette
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(
                                        if (selected) 3.dp else 1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    )
                                    .padding(3.dp)
                                    .background(PaletteTokens.get(palette, false, false).accent, CircleShape)
                                    .clickable { viewModel.setPalette(palette) },
                            )
                            Text(
                                palette.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                EZSegmentedSelector(
                    options = ThemeMode.entries,
                    selected = state.theme.mode,
                    onSelect = viewModel::setMode,
                    label = { mode -> mode.name.lowercase().replaceFirstChar { it.uppercase() } },
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("AMOLED (dark only)", state.theme.amoled) { viewModel.setAmoled(it) }
                ToggleRow("Reduce motion", state.theme.reduceMotion) { viewModel.setReduceMotion(it) }
                ToggleRow("Reduce transparency", state.theme.reduceTransparency) { viewModel.setReduceTransparency(it) }
            }
        }

        item {
            GlassCard {
                Text("Notifications", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                ToggleRow("Expenses", state.notifications.expenses) { viewModel.setNotification("expenses", it) }
                ToggleRow("Settlements", state.notifications.settlements) { viewModel.setNotification("settlements", it) }
                ToggleRow("Comments", state.notifications.comments) { viewModel.setNotification("comments", it) }
                ToggleRow("Members", state.notifications.members) { viewModel.setNotification("members", it) }
                ToggleRow("Other", state.notifications.other) { viewModel.setNotification("other", it) }
            }
        }

        item {
            GlassCard {
                Text("Security", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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
            }
        }

        item {
            GlassCard {
                Text("Munim (BYOK AI)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Munim is the optional AI assistant. It stays off until you enable it and add your own provider key; the assistant engine arrives in a later phase. Your key will be stored only on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Enable Munim", state.theme.munimEnabled) { viewModel.setMunimEnabled(it) }
            }
        }

        item {
            EZButton("Sign out", onClick = viewModel::signOut)
        }
    }
}

