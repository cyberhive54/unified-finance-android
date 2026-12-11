package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.parseDockMaterial

/** Dock & Munim edges sub-screen (step 35): body moved from the old single list. */
@Composable
fun DockSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var thickDraft by remember(state.theme.munimEdgeThicknessDp) {
        mutableFloatStateOf(state.theme.munimEdgeThicknessDp)
    }
    var heightDraft by remember(state.theme.munimEdgeHeightDp) {
        mutableFloatStateOf(state.theme.munimEdgeHeightDp)
    }
    SettingsList(modifier) {
        item {
            GlassCard {
                Text(
                    "Dock material applies everywhere. Complete opaque is the default.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                EZPillRow(
                    options = DockMaterial.entries,
                    selected = parseDockMaterial(state.theme.dockMaterial),
                    onSelect = viewModel::setDockMaterial,
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Munim lives on the screen-edge lines at dock height. Pull inward from either line and release past halfway to open it. Thickness 2–10dp, height 40–200dp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Left edge line", state.theme.munimEdgeLeftEnabled) { viewModel.setMunimEdgeLeftEnabled(it) }
                ToggleRow("Right edge line", state.theme.munimEdgeRightEnabled) { viewModel.setMunimEdgeRightEnabled(it) }
                Spacer(Modifier.height(4.dp))
                Text("Line thickness ${"%.1f".format(thickDraft)}dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = thickDraft,
                    onValueChange = { thickDraft = it },
                    onValueChangeFinished = { viewModel.setMunimEdgeThicknessDp(thickDraft) },
                    valueRange = 2f..10f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Line height ${heightDraft.toInt()}dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = heightDraft,
                    onValueChange = { heightDraft = it },
                    onValueChangeFinished = { viewModel.setMunimEdgeHeightDp(heightDraft) },
                    valueRange = 40f..200f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
