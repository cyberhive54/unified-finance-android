package com.ezfinance.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.GlassPrefs
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule

/**
 * Real refraction through Kyant Backdrop (AGSL), never alpha+blur.
 * Effect order is fixed: vibrancy → blur → lens. `lens()` requires a
 * CornerBasedShape, so the default is RoundedCornerShape.
 *
 * Pass a backdrop whose source is a SIBLING of this surface. Nesting the source
 * inside the glass creates a render-feedback loop and stops the shader.
 */
@Composable
fun GlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    // Phase 4 scope rule: dock + header chrome omit this and follow user glass
    // prefs; sheets/dialogs/popups pass StandardGlassPrefs to stay recipe-fixed.
    glassPrefsOverride: GlassPrefs? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val glassPrefs = glassPrefsOverride ?: LocalGlassPrefs.current
    if (LocalReduceTransparency.current) {
        // Off path keeps shape and hit target; only the paint changes.
        Box(modifier.background(colors.glass.copy(alpha = 1f), shape), content = content)
    } else {
        Box(
            modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                // Wider rim: the default directional highlight nearly vanishes on 48dp circles.
                // Surface rim is half the puck rim pref (puck default 2dp = surface default 1dp).
                highlight = { Highlight(width = (glassPrefs.rimDp * 0.5f).dp) },
                effects = {
                    vibrancy()
                    blur((8f * glassPrefs.blurPct / 100f).dp.toPx())
                    if (glassPrefs.refraction) {
                        lens(16f.dp.toPx(), 32f.dp.toPx())
                    }
                },
            ),
            content = content,
        )
    }
}

/**
 * The selected element inside a glass container: a true refracting "puck".
 * Lens samples inward with chromatic aberration, plus a directional highlight
 * and inner/outer shadows so the capsule reads as thick glass, not a tinted pill.
 * The backdrop source must be a sibling, never nested inside this surface.
 *
 * Recipe follows the BeatWave reference anatomy (mockup sheet section 2b): the puck is a
 * DARKER inset capsule inside the bar, told apart by a thin specular rim (the directional
 * Highlight) — never by a coloured border or a light fill, which reads as an outlined chip.
 * Lens height is a quarter of the 48dp puck's short side (12dp, max refraction 24dp) so the
 * rim visibly bends the content behind it without the top/bottom refractions meeting.
 */
@Composable
fun GlassPuck(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val glassPrefs = LocalGlassPrefs.current
    val tintScale = glassPrefs.tintPct / 100f
    // Inset tint: dark themes darken the puck below the bar (reference anatomy); light
    // themes keep a milky glass tint so the puck stays a touch deeper than the frosted bar.
    val puckTint = if (LocalIsDarkTheme.current) {
        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f * tintScale)
    } else {
        colors.glass.copy(alpha = 0.75f * tintScale)
    }
    if (LocalReduceTransparency.current) {
        Box(modifier.background(colors.glass.copy(alpha = 1f), Capsule()), content = content)
    } else {
        Box(
            modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    if (glassPrefs.refraction) {
                        lens(12f.dp.toPx(), 24f.dp.toPx(), chromaticAberration = true)
                    }
                },
                highlight = { Highlight(width = glassPrefs.rimDp.dp) },
                shadow = { Shadow(radius = 8.dp) },
                innerShadow = { InnerShadow(radius = 8.dp) },
                onDrawSurface = { drawRect(puckTint) },
            ),
            content = content,
        )
    }
}

/**
 * Convenience host for one glass card: the recorded ground and the glass are
 * siblings inside the same box. Callers with a page-wide backdrop should use
 * [GlassSurface] directly so every floating control samples the same source.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    ground: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    },
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { ground() }
        GlassSurface(backdrop = backdrop, modifier = Modifier.fillMaxSize(), shape = shape, content = content)
    }
}
