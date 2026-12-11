package com.ezfinance.app.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.munim.pullCrossedHalfway
import com.ezfinance.app.data.munim.pullHintStage
import com.ezfinance.app.data.munim.pullHintText
import com.ezfinance.app.data.munim.pullProgress
import com.ezfinance.app.data.munim.stretchThicknessDp
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

private fun hubIcon(hub: String, selected: Boolean): ImageVector = when (hub) {
    Hubs.DASHBOARD -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    Hubs.FINANCE -> if (selected) Icons.Filled.AccountCircle else Icons.Outlined.AccountCircle
    Hubs.LEDGER -> if (selected) Icons.AutoMirrored.Filled.List else Icons.AutoMirrored.Outlined.List
    Hubs.SPLITEE -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
    Hubs.INBOX -> if (selected) Icons.Filled.Email else Icons.Outlined.Email
    else -> Icons.Filled.Home
}

/**
 * Fixed dock, 60dp tall (UI_POLISH §4): five flex-equal slots, 74×52 puck with
 * uniform 4dp vertical margins and edge-clamped horizontal travel (2dp inner
 * margin always kept). Paint follows the user-selected [DockMaterial];
 * complete opaque is the default.
 */
@Composable
fun FixedDock(
    backdrop: Backdrop,
    selectedHub: String?,
    onHubTap: (String) -> Unit,
    material: DockMaterial,
    modifier: Modifier = Modifier,
    inboxBadge: Int = 0,
) {
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val puckTint = if (dark) {
        lerp(scheme.surface, colors.accent, 0.20f)
    } else {
        lerp(scheme.surface, colors.accent, 0.16f)
    }
    val capsuleColor = scheme.onSurface
    val idleColor = scheme.onSurfaceVariant

    BoxWithConstraints(modifier.height(60.dp)) {
        val slotWidth = (maxWidth - 12.dp - 8.dp) / 5
        val selectedIndex = Hubs.all.indexOf(selectedHub).coerceAtLeast(0)
        val puckX by animateDpAsState(
            targetValue = dockPuckLeftDp(selectedIndex, slotWidth.value, maxWidth.value).dp,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-x",
        )
        val puckAlpha by animateFloatAsState(
            targetValue = if (selectedHub == null) 0f else 1f,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-alpha",
        )
        Box(Modifier.fillMaxSize()) {
            // Dock container paint by material.
            when (material) {
                DockMaterial.OPAQUE -> Box(
                    Modifier
                        .fillMaxSize()
                        .clip(Capsule())
                        .background(scheme.surface)
                        .border(1.dp, scheme.outlineVariant, Capsule()),
                )
                DockMaterial.LIQUID_OPAQUE -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(Capsule())
                            .background(scheme.surface)
                            .border(1.dp, scheme.outlineVariant, Capsule()),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(Capsule())
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.20f), Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                                ),
                            ),
                    )
                }
                DockMaterial.TRANSLUCENT -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(Capsule())
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { Capsule() },
                                highlight = { Highlight(width = 1.dp) },
                                effects = {
                                    vibrancy()
                                    blur(16.dp.toPx())
                                },
                                onDrawSurface = { drawRect(scheme.surface.copy(alpha = 0.84f)) },
                            ),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(Capsule())
                            .border(1.dp, scheme.outlineVariant, Capsule()),
                    )
                }
                DockMaterial.REFRACTIVE -> GlassSurface(
                    backdrop = backdrop,
                    shape = Capsule(),
                    modifier = Modifier.fillMaxSize(),
                ) {}
            }
            // Puck paint by material.
            val puckModifier = Modifier
                .offset(x = puckX, y = 4.dp)
                .width(74.dp)
                .height(52.dp)
                .alpha(puckAlpha)
            when (material) {
                DockMaterial.REFRACTIVE -> GlassPuck(backdrop = backdrop, modifier = puckModifier) {}
                DockMaterial.TRANSLUCENT -> Box(
                    puckModifier
                        .clip(Capsule())
                        .background(colors.accent.copy(alpha = 0.30f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), Capsule()),
                )
                DockMaterial.LIQUID_OPAQUE -> Box(
                    puckModifier
                        .clip(Capsule())
                        .background(puckTint),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(Capsule())
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                                ),
                            ),
                    )
                }
                DockMaterial.OPAQUE -> Box(
                    puckModifier
                        .clip(Capsule())
                        .background(puckTint),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Hubs.all.forEachIndexed { index, hub ->
                    if (index > 0) Spacer(Modifier.width(2.dp))
                    val selected = hub == selectedHub
                    val tint = if (selected) capsuleColor else idleColor
                    Pressable(
                        onClick = { onHubTap(hub) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .semantics { this.selected = selected },
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                Icon(
                                    hubIcon(hub, selected),
                                    contentDescription = DockGraph.label(hub),
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                                if (hub == Hubs.INBOX && inboxBadge > 0) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = (-4).dp)
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(scheme.error),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            if (inboxBadge > 9) "9+" else inboxBadge.toString(),
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onError,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                DockGraph.label(hub),
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Munim edge lines + pull-to-open (UI_POLISH §4): 4dp-default gradient lines flush
 * with both screen edges at dock height (user thickness/height/edges from Settings).
 * Pulling inward stretches a dotted line (thickness grows to a 12dp cap) with a
 * sparkle chip at its tip, dims/blurs reports via [onProgress], shows the halfway
 * guide + progressive instructions, and activates only on release past halfway.
 * Pull-only: a tap does not activate. Lines stay present (faded) when the dock hides.
 */
@Composable
fun MunimEdgeLayer(
    thicknessDp: Float,
    heightDp: Float,
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    faded: Boolean,
    imeVisible: Boolean,
    onProgress: (Float) -> Unit,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val pull = remember { Animatable(0f) }
    var draggingSide by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
    ) {
        val screenWPx = with(density) { maxWidth.toPx() }
        val progress = pullProgress(pull.value, screenWPx)
        SideEffect { onProgress(progress) }
        val lineAlpha by animateFloatAsState(
            targetValue = if (imeVisible) 0f else if (faded) 0.45f else 1f,
            animationSpec = motionSpec(LocalReduceMotion.current),
            label = "munim-edge-alpha",
        )
        val lineHeight = heightDp.dp
        // Visual line never extends above the dock's height (UI_POLISH step 34):
        // content may only be covered by the dock within its own bounds. The
        // invisible grab zone still uses the full user-set height.
        val visualHeight = minOf(heightDp, 60f).dp
        val crossed = pullCrossedHalfway(pull.value, screenWPx)

        // Edge lines + gesture hit zones (12dp wide, flush to each edge).
        listOf("left" to leftEnabled, "right" to rightEnabled).forEach { (side, enabled) ->
            if (!enabled) return@forEach
            Box(
                Modifier
                    .align(if (side == "left") Alignment.BottomStart else Alignment.BottomEnd)
                    .width(12.dp)
                    .height(lineHeight)
                    .pointerInput(side, screenWPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var dist = 0f
                            var started = false
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull() ?: break
                                val candidate = (dist +
                                    if (side == "right") -change.positionChange().x else change.positionChange().x)
                                    .coerceIn(0f, screenWPx)
                                if (!started && candidate > viewConfiguration.touchSlop) {
                                    started = true
                                    draggingSide = side
                                }
                                if (started) {
                                    change.consume()
                                    dist = candidate
                                    scope.launch { pull.snapTo(dist) }
                                }
                            } while (event.changes.any { it.pressed })
                            if (started) {
                                val activate = pullCrossedHalfway(dist, screenWPx)
                                draggingSide = null
                                scope.launch {
                                    pull.animateTo(
                                        0f,
                                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                                if (activate) onActivate()
                            } else {
                                down.consume()
                            }
                        }
                    },
            ) {
                Box(
                    Modifier
                        .align(if (side == "left") Alignment.BottomStart else Alignment.BottomEnd)
                        .width(thicknessDp.dp)
                        .height(visualHeight)
                        .clip(
                            RoundedCornerShape(
                                topStart = if (side == "right") 6.dp else 0.dp,
                                bottomStart = if (side == "right") 6.dp else 0.dp,
                                topEnd = if (side == "left") 6.dp else 0.dp,
                                bottomEnd = if (side == "left") 6.dp else 0.dp,
                            ),
                        )
                        .background(Brush.verticalGradient(listOf(colors.accentStrong, colors.accent)))
                        .alpha(lineAlpha),
                )
            }
        }

        if (pull.value > 0f) {
            // Screen dim while stretching (blur applied by the scaffold's content layer).
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f * progress)),
            )
            // Halfway guide.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .height(visualHeight)
                    .width(2.dp),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(
                        color = if (crossed) colors.accentStrong else colors.accent.copy(alpha = 0.75f),
                        start = Offset(size.width / 2, 0f),
                        end = Offset(size.width / 2, size.height),
                        strokeWidth = size.width,
                        pathEffect = if (crossed) null else PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    )
                }
            }
            // Dotted stretch line + tip chip.
            val side = draggingSide ?: "right"
            val thickDp = stretchThicknessDp(thicknessDp, progress).dp
            // Container already pads 12dp at the bottom; centre the bar on the line zone.
            val barBottom = (visualHeight / 2 - thickDp / 2).coerceAtLeast(0.dp)
            Box(
                Modifier
                    .align(if (side == "left") Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(bottom = barBottom)
                    .width(with(density) { pull.value.toDp() })
                    .height(thickDp),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val dotR = (thickDp.toPx() / 2f - 0.8.dp.toPx()).coerceAtLeast(1.2f)
                    val spacing = maxOf(10.dp.toPx(), thickDp.toPx() * 2.6f)
                    var x = spacing / 2f
                    while (x < size.width) {
                        drawCircle(colors.accentStrong, dotR, Offset(x, size.height / 2))
                        x += spacing
                    }
                }
                val iconP = ((progress - 0.08f) / 0.3f).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .align(if (side == "left") Alignment.CenterEnd else Alignment.CenterStart)
                        .offset(x = if (side == "left") 19.dp else (-19).dp)
                        .size(38.dp)
                        .graphicsLayer {
                            scaleX = 0.6f + 0.4f * iconP
                            scaleY = 0.6f + 0.4f * iconP
                            alpha = iconP
                        }
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(colors.accentStrong, colors.accent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .border(2.dp, scheme.background, CircleShape),
                    )
                }
            }
            // Progressive instruction chip above the guide.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = visualHeight + 14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (crossed) colors.accent else scheme.surface.copy(alpha = 0.82f))
                    .border(1.dp, if (crossed) colors.accent else scheme.outlineVariant, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    pullHintText(pullHintStage(pull.value, screenWPx)),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (crossed) scheme.onPrimary else scheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}
