package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.feature.munim.MunimSettingsSection

/**
 * Munim sub-screen (Settings redesign): BYOK section first (Enable Munim lives
 * at its top), then the edge-line styling moved out of Dock.
 */
@Composable
fun MunimSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var thickDraft by remember(state.theme.munimEdgeThicknessDp) {
        mutableFloatStateOf(state.theme.munimEdgeThicknessDp)
    }
    var heightDraft by remember(state.theme.munimEdgeHeightDp) {
        mutableFloatStateOf(state.theme.munimEdgeHeightDp)
    }
    SettingsList(modifier) {
        item {
            MunimSettingsSection()
        }
        item {
            SettingsInsetCard {
                Text(
                    "Edge lines",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Munim lives on the gradient lines at both screen edges, floating just above the dock. Pull inward from either line and release past halfway to open Munim. Thickness 2–10dp, height 40–200dp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Left edge line", state.theme.munimEdgeLeftEnabled) { viewModel.setMunimEdgeLeftEnabled(it) }
                ToggleRow("Right edge line", state.theme.munimEdgeRightEnabled) { viewModel.setMunimEdgeRightEnabled(it) }
                Spacer(Modifier.height(4.dp))
                SettingsSliderRow(
                    label = "Line thickness",
                    valueText = "${"%.1f".format(thickDraft)}dp",
                    value = thickDraft,
                    valueRange = 2f..10f,
                    onValueChange = { thickDraft = it },
                    onValueChangeFinished = { viewModel.setMunimEdgeThicknessDp(thickDraft) },
                )
                SettingsSliderRow(
                    label = "Line height",
                    valueText = "${heightDraft.toInt()}dp",
                    value = heightDraft,
                    valueRange = 40f..200f,
                    onValueChange = { heightDraft = it },
                    onValueChangeFinished = { viewModel.setMunimEdgeHeightDp(heightDraft) },
                )
            }
        }
    }
}
