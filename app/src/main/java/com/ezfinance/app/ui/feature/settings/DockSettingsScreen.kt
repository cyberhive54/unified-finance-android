package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.GlassPrefs
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.StandardGlassPrefs
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.theme.toGlassPrefs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule

/**
 * Dock sub-screen (Settings redesign): dock material + the glass paint controls
 * that only apply to glass dock materials. Munim edge styling lives in Munim.
 */
@Composable
fun DockSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val material = parseDockMaterial(state.theme.dockMaterial)
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Dock material applies everywhere. Complete opaque is the default.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                EZPillRow(
                    options = DockMaterial.entries,
                    selected = material,
                    onSelect = viewModel::setDockMaterial,
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Munim opens from the screen-edge lines floating just above the dock — its styling and Enable switch live in Settings → Munim.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            GlassSection(viewModel, material)
        }
    }
}

/**
 * Glass paint controls (blur / rim / tint / refraction). Active only when a
 * glass dock material is selected; under opaque materials they explain why
 * they are paused instead of silently doing nothing.
 */
@Composable
private fun GlassSection(viewModel: SettingsViewModel, material: DockMaterial) {
    val state by viewModel.uiState.collectAsState()
    val glassActive = material == DockMaterial.REFRACTIVE || material == DockMaterial.TRANSLUCENT
    var draft by remember { mutableStateOf(state.theme.toGlassPrefs()) }
    var draggingGlass by remember { mutableStateOf(false) }
    val sound = rememberFeedbackSound()
    LaunchedEffect(state.theme) {
        if (!draggingGlass) draft = state.theme.toGlassPrefs()
    }
    SettingsInsetCard {
        Text(
            "Glass",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (glassActive) {
                "These controls change only the glass paint — never size or tap targets. Refraction applies to Transparent refracted; blur, rim and tint apply to both glass materials."
            } else {
                "Pick Transparent refracted or Translucent above to use the glass controls. The preview still shows the paint you are tuning."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        GlassPreview(prefs = draft, draftOnly = !glassActive)
        Spacer(Modifier.height(8.dp))
        Text(
            "Reduce transparency in Appearance always wins over these sliders.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.alpha(if (glassActive) 1f else 0.45f)) {
            ToggleRow("Refraction", draft.refraction) {
                if (material == DockMaterial.REFRACTIVE) {
                    draft = draft.copy(refraction = it)
                    viewModel.setGlassRefraction(it)
                }
            }
            if (material == DockMaterial.TRANSLUCENT) {
                Text(
                    "Refraction needs the Transparent refracted material — Translucent blurs without bending.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
            }
            GlassSliderRow(
                label = "Blur ${draft.blurPct}%",
                value = draft.blurPct.toFloat(),
                valueRange = 0f..100f,
                enabled = glassActive,
                onDragStart = { draggingGlass = true },
                onValueChange = { draft = draft.copy(blurPct = it.toInt()) },
                onValueChangeFinished = {
                    draggingGlass = false
                    if (glassActive) viewModel.setGlassBlurPct(draft.blurPct)
                },
            )
            GlassSliderRow(
                label = "Rim ${"%.1f".format(draft.rimDp)}dp",
                value = draft.rimDp,
                valueRange = 0.5f..3f,
                enabled = glassActive,
                onDragStart = { draggingGlass = true },
                onValueChange = { draggingGlass = true; draft = draft.copy(rimDp = it) },
                onValueChangeFinished = {
                    draggingGlass = false
                    if (glassActive) viewModel.setGlassRimDp(draft.rimDp)
                },
            )
            GlassSliderRow(
                label = "Tint darkness ${draft.tintPct}%",
                value = draft.tintPct.toFloat(),
                valueRange = 0f..100f,
                enabled = glassActive,
                onDragStart = { draggingGlass = true },
                onValueChange = { draft = draft.copy(tintPct = it.toInt()) },
                onValueChangeFinished = {
                    draggingGlass = false
                    if (glassActive) viewModel.setGlassTintPct(draft.tintPct)
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Pressable(onClick = {
            draft = StandardGlassPrefs
            viewModel.setGlassRefraction(StandardGlassPrefs.refraction)
            viewModel.setGlassBlurPct(StandardGlassPrefs.blurPct)
            viewModel.setGlassRimDp(StandardGlassPrefs.rimDp)
            viewModel.setGlassTintPct(StandardGlassPrefs.tintPct)
            sound(FeedbackSound.Tick)
        }) {
            Text(
                "Reset glass to recipe defaults",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

/** Live miniature dock repainting with the draft glass prefs as sliders move. */
@Composable
private fun GlassPreview(prefs: GlassPrefs, draftOnly: Boolean) {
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
            ) {
                // Contrast content behind the glass so refraction has real edges to bend.
                Column(
                    Modifier.padding(horizontal = 18.dp, vertical = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(150, 96, 180).forEach { barWidth ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(colors.accentSoft))
                            Spacer(Modifier.width(10.dp))
                            Box(
                                Modifier
                                    .width(barWidth.dp)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GlassSurface(backdrop = backdrop, shape = Capsule()) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(84.dp).height(48.dp)) {
                            GlassPuck(backdrop = backdrop, modifier = Modifier.fillMaxWidth().height(48.dp)) {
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
                    if (draftOnly) {
                        "Draft preview — applied only with a glass dock material"
                    } else {
                        "Preview — dock puck + glass bar"
                    },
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
    enabled: Boolean,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    Slider(
        value = value,
        onValueChange = { if (enabled) { onDragStart(); onValueChange(it) } },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}
