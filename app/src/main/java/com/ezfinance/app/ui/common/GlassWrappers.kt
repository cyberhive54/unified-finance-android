package com.ezfinance.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.StandardGlassPrefs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule

/**
 * Phase 2 of the glass rollout — shared surface wrappers.
 *
 * Everything delegates to [GlassSurface] / [GlassPanel] from phase 1. Never add a second backdrop
 * source or another blur: one `rememberLayerBackdrop()` per screen feeds every floating control, and
 * a backdrop's source must be a sibling of the glass, never nested.
 *
 * Material policy (mirrors the web decision):
 *  - chrome, sheets, dialogs and the single summary card per page **refract**;
 *  - cards inside scrolling lists, fields and buttons are **solid `surface` with a rim**, because a
 *    lens shader per visible `LazyColumn` row janks on low-end hardware.
 *
 * Readable text always sits over a `surface` scrim, never raw glass, so contrast stays >= 4.5:1.
 */

private val CardShape = RoundedCornerShape(12.dp)
private val ControlShape = RoundedCornerShape(8.dp)
private val DialogShape = RoundedCornerShape(14.dp)
private val SheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

/** The scrim that keeps text legible while still letting the refracting edge read as glass. */
private val scrim: Color
    @Composable get() = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)

/**
 * Theme-tinted ambient wash. A lens over a flat background refracts nothing visible, so every
 * self-hosted glass surface sits on this instead of a bare `bg` fill. Same technique as the dock.
 */
@Composable
private fun AmbientGround() {
    val colors = LocalAppColors.current
    val bg = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .fillMaxSize()
            .background(bg)
            .background(
                Brush.verticalGradient(
                    listOf(colors.accentSoft.copy(alpha = 0.35f), Color.Transparent),
                ),
            ),
    )
}

/**
 * Drop-in replacement for [EZCard]: identical padding, radius and edge, so callers swap
 * `EZCard { … }` for `GlassCard { … }` with no layout change. Solid by design (see policy above).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
            .padding(16.dp),
        content = content,
    )
}

/**
 * The one summary/KPI surface per page — the only content card that refracts. Self-hosting: it
 * records its own ambient ground and draws the glass over it, so no caller has to thread a
 * backdrop through. Content sits on a translucent `surface` scrim, which keeps numbers sharp while
 * the refracted bezel reads at the edge.
 */
@Composable
fun GlassSummaryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { AmbientGround() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = CardShape,
            glassPrefsOverride = StandardGlassPrefs,
        ) {
            Column(
                Modifier
                    .padding(1.dp)
                    .clip(CardShape)
                    .background(scrim)
                    .padding(16.dp),
                content = content,
            )
        }
    }
}

enum class GlassButtonKind { Primary, Secondary }

/** Solid button with a rim; press feedback and haptics come from [Pressable]. 48dp target. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: GlassButtonKind = GlassButtonKind.Primary,
    enabled: Boolean = true,
) {
    val colors = LocalAppColors.current
    val fill = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        kind == GlassButtonKind.Primary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        kind == GlassButtonKind.Primary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ControlShape)
                .background(fill)
                .border(1.dp, colors.glass, ControlShape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = contentColor)
        }
    }
}

/**
 * The one pill item paint, shared by [EZPillRow] and standalone chips. Solid surface with a
 * rim (pills are content, not chrome — no refraction). Selected = accent-soft fill + 1.5dp
 * accent border + accentStrong semibold text: three signals, because the accent-soft fill
 * alone is near-invisible in AMOLED (forest #021409 on black). Width never changes on
 * selection — no checkmark. See SelectorPills.kt and the glass-dock mockup sheet.
 */
@Composable
fun GlassPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: Int? = null,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.surfaceVariant
            selected -> colors.accentSoft
            else -> scheme.surface
        },
        label = "pill-fill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (enabled && selected) colors.accent else scheme.outlineVariant,
        label = "pill-border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (enabled && selected) 1.5.dp else 1.dp,
        label = "pill-border-width",
    )
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(Capsule())
                .background(fill)
                .border(borderWidth, borderColor, Capsule())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                        selected -> colors.accentStrong
                        else -> scheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
                if (badge != null && badge > 0) {
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Box(
                        Modifier
                            .heightIn(min = 20.dp)
                            .clip(Capsule())
                            .background(if (selected) colors.accent else scheme.surfaceVariant)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (badge > 99) "99+" else badge.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Bottom-sheet surface for drawers. Refracting; content on a scrim. Self-hosting. */
@Composable
fun GlassSheet(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { AmbientGround() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = SheetShape,
            glassPrefsOverride = StandardGlassPrefs,
        ) {
            Column(
                Modifier
                    .padding(1.dp)
                    .clip(SheetShape)
                    .background(scrim)
                    .padding(16.dp),
                content = content,
            )
        }
    }
}

/** Centred dialog surface: refracting edge, scrimmed content column. Self-hosting. */
@Composable
fun GlassDialog(
    modifier: Modifier = Modifier,
    shape: Shape = DialogShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { AmbientGround() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier,
            shape = shape,
            glassPrefsOverride = StandardGlassPrefs,
        ) {
            Column(
                Modifier
                    .padding(1.dp)
                    .clip(shape)
                    .background(scrim)
                    .padding(16.dp),
                content = content,
            )
        }
    }
}

/**
 * Field shell. Deliberately does not re-implement input: it delegates to [EZField] so there is one
 * form control implementation. Present so screens can swap material in one place later.
 */
@Composable
fun GlassField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    password: Boolean = false,
) {
    EZField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        error = error,
        singleLine = singleLine,
        password = password,
    )
}

/** A 48dp labelled row inside a card, used by Settings-style lists. */
@Composable
fun GlassRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
