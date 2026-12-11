package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.theme.GlassPrefs
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.toGlassPrefs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule

/** Glass sub-screen (step 35): body moved verbatim from the old single list. */
@Composable
fun GlassSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    SettingsList(modifier) {
        item {
            var draft by remember { mutableStateOf(state.theme.toGlassPrefs()) }
            var draggingGlass by remember { mutableStateOf(false) }
            LaunchedEffect(state.theme) {
                if (!draggingGlass) draft = state.theme.toGlassPrefs()
            }
            GlassCard {
                Spacer(Modifier.height(8.dp))
                GlassPreview(draft)
                Spacer(Modifier.height(8.dp))
                Text(
                    "These controls change only the glass paint — never size or tap targets. List cards stay solid for performance. Reduce transparency in Appearance always wins.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ToggleRow("Refraction", draft.refraction) {
                    draft = draft.copy(refraction = it)
                    viewModel.setGlassRefraction(it)
                }
                GlassSliderRow(
                    label = "Blur ${draft.blurPct}%",
                    value = draft.blurPct.toFloat(),
                    valueRange = 0f..100f,
                    onDragStart = { draggingGlass = true },
                    onValueChange = { draft = draft.copy(blurPct = it.toInt()) },
                    onValueChangeFinished = {
                        draggingGlass = false
                        viewModel.setGlassBlurPct(draft.blurPct)
                    },
                )
                GlassSliderRow(
                    label = "Rim ${"%.1f".format(draft.rimDp)}dp",
                    value = draft.rimDp,
                    valueRange = 0.5f..3f,
                    onDragStart = { draggingGlass = true },
                    onValueChange = { draggingGlass = true; draft = draft.copy(rimDp = it) },
                    onValueChangeFinished = {
                        draggingGlass = false
                        viewModel.setGlassRimDp(draft.rimDp)
                    },
                )
                GlassSliderRow(
                    label = "Tint darkness ${draft.tintPct}%",
                    value = draft.tintPct.toFloat(),
                    valueRange = 0f..100f,
                    onDragStart = { draggingGlass = true },
                    onValueChange = { draft = draft.copy(tintPct = it.toInt()) },
                    onValueChangeFinished = {
                        draggingGlass = false
                        viewModel.setGlassTintPct(draft.tintPct)
                    },
                )
            }
        }
    }
}

/** Live miniature dock repainting with the draft glass prefs as sliders move. */
@Composable
private fun GlassPreview(prefs: GlassPrefs) {
    val backdrop = rememberLayerBackdrop()
    val colors = LocalAppColors.current
    CompositionLocalProvider(LocalGlassPrefs provides prefs) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.background)
                    .background(
                        Brush.verticalGradient(
                            listOf(colors.accentSoft.copy(alpha = 0.45f), Color.Transparent),
                        ),
                    )
                    .layerBackdrop(backdrop),
            )
            Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GlassSurface(backdrop = backdrop, shape = Capsule()) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(84.dp).height(48.dp)) {
                            GlassPuck(backdrop = backdrop, modifier = Modifier.fillMaxSize()) {
                                Text(
                                    "Home",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Finance",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Ledger",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Preview — dock puck + glass bar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GlassSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    Slider(
        value = value,
        onValueChange = { onDragStart(); onValueChange(it) },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        modifier = Modifier.fillMaxWidth(),
    )
}
