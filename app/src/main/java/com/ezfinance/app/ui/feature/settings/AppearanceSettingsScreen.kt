package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode

/** Appearance sub-screen (Phase 1 redesign): Theme group, then Mode & options group. */
@Composable
fun AppearanceSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Theme",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Colour palette, applied across the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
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
            }
        }
        item {
            SettingsInsetCard {
                SettingsControlRow("Mode") {
                    EZSegmentedSelector(
                        options = ThemeMode.entries,
                        selected = state.theme.mode,
                        onSelect = viewModel::setMode,
                        label = { mode -> mode.name.lowercase().replaceFirstChar { it.uppercase() } },
                    )
                }
                Spacer(Modifier.height(12.dp))
                ToggleRow("AMOLED (dark only)", state.theme.amoled) { viewModel.setAmoled(it) }
                ToggleRow("Reduce motion", state.theme.reduceMotion) { viewModel.setReduceMotion(it) }
                ToggleRow("Reduce transparency", state.theme.reduceTransparency) { viewModel.setReduceTransparency(it) }
                SettingsFootnote("Density (comfortable / compact) is stored on the account and applies on web; Android spacing follows in a later pass.")
            }
        }
    }
}
