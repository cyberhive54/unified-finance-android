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
import com.ezfinance.app.ui.theme.LocalAppColors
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
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    if (LocalReduceTransparency.current) {
        // Off path keeps shape and hit target; only the paint changes.
        Box(modifier.background(colors.glass.copy(alpha = 1f), shape), content = content)
    } else {
        Box(
            modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                // Wider rim: the default directional highlight nearly vanishes on 48dp circles.
                highlight = { Highlight(width = 1.dp) },
                effects = {
                    vibrancy()
                    blur(8f.dp.toPx())
                    lens(16f.dp.toPx(), 32f.dp.toPx())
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
 */
@Composable
fun GlassPuck(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val puckTint = colors.glass.copy(alpha = 0.5f)
    if (LocalReduceTransparency.current) {
        Box(modifier.background(colors.glass.copy(alpha = 1f), Capsule()), content = content)
    } else {
        Box(
            modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    lens(10f.dp.toPx(), 14f.dp.toPx(), chromaticAberration = true)
                },
                highlight = { Highlight(width = 2.dp) },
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
