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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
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
import androidx.compose.ui.graphics.TransformOrigin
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
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

/** Collapsed (+) bar geometry: the morph ends as a 56dp circle in the dock's right-end slot. */
const val DOCK_COLLAPSED_SIZE_DP = 56f
const val DOCK_BAR_HEIGHT_DP = 60f
private const val DOCK_MORPH_MIN_DP = 40f

/**
 * Pure morph geometry (JVM-testable): bar width while the dock springs from
 * full width to the collapsed circle. [collapseFraction] may overshoot
 * slightly past 0..1 (spring bounce); the width follows the overshoot within
 * sane bounds so the settle reads as liquid, never collapsing to nothing.
 */
fun dockMorphBarWidthDp(fullWidthDp: Float, collapseFraction: Float): Float {
    val f = collapseFraction.coerceIn(-0.08f, 1.12f)
    return (fullWidthDp + (DOCK_COLLAPSED_SIZE_DP - fullWidthDp) * f).coerceAtLeast(DOCK_MORPH_MIN_DP)
}

fun dockMorphBarHeightDp(collapseFraction: Float): Float {
    val f = collapseFraction.coerceIn(-0.08f, 1.12f)
    return (DOCK_BAR_HEIGHT_DP + (DOCK_COLLAPSED_SIZE_DP - DOCK_BAR_HEIGHT_DP) * f)
        .coerceAtLeast(DOCK_MORPH_MIN_DP)
}

/** Slots/labels are fully gone shortly past halfway; the + arrives right after. */
fun dockSlotsAlpha(collapseFraction: Float): Float =
    (1f - collapseFraction.coerceIn(0f, 1f) * 1.8f).coerceIn(0f, 1f)

fun dockPlusAlpha(collapseFraction: Float): Float =
    ((collapseFraction.coerceIn(0f, 1f) - 0.45f) / 0.55f).coerceIn(0f, 1f)

private fun hubIcon(hub: String, selected: Boolean): ImageVector = when (hub) {
    Hubs.DASHBOARD -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    // Audit L7: Finance reads as a wallet (money), Splitee as people (group) —
    // AccountCircle/Person read as profile/account instead. Custom stroke vectors
    // (material-icons-core is a slim 50-icon set without wallet/group glyphs).
    Hubs.FINANCE -> com.ezfinance.app.ui.common.WalletIcon
    Hubs.LEDGER -> if (selected) Icons.AutoMirrored.Filled.List else Icons.AutoMirrored.Outlined.List
    Hubs.SPLITEE -> com.ezfinance.app.ui.common.GroupPeopleIcon
    else -> Icons.Filled.Home
}

/**
 * Fixed dock, 60dp tall (UI_POLISH §4): five flex-equal visual slots —
 * four hub slots (74×52 puck, uniform 4dp vertical margins, edge-clamped
 * horizontal travel, 2dp inner margin always kept) around a centre +
 * action slot ([onCenterPlusClick], opens the fused QuickAdd sheet; Inbox
 * lives in the header now). Paint follows the user-selected [DockMaterial];
 * complete opaque is the default.
 *
 * Scroll morph (user-locked): [collapseFraction] 0→1 springs the bar from
 * full width into a 56dp circle anchored at the dock's right end — slots and
 * puck fade/scale out toward that edge, then a single liquid-glass **+**
 * fades/scales in. [onCollapsedPlusClick] is the collapsed +'s tap handler
 * (currently a placeholder; its feature lands later).
 */
@Composable
fun FixedDock(
    backdrop: Backdrop,
    selectedHub: String?,
    onHubTap: (String) -> Unit,
    material: DockMaterial,
    modifier: Modifier = Modifier,
    collapseFraction: Float = 0f,
    onCollapsedPlusClick: () -> Unit = {},
    onCenterPlusClick: () -> Unit = {},
) {
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    // Glass paint prefs drive the Translucent dock too (Settings → Dock → Glass);
    // at 100% they reproduce the previous hard-coded values (24dp blur scale is
    // the bar's own recipe; tint 100% = 0.84 surface alpha).
    val glassPrefs = LocalGlassPrefs.current
    val translucentBlurPx = with(LocalDensity.current) { (24f * glassPrefs.blurPct / 100f).dp.toPx() }
    val translucentAlpha = (0.84f * glassPrefs.tintPct / 100f).coerceIn(0.25f, 0.95f)
    val translucentPuckAlpha = (0.30f * glassPrefs.tintPct / 100f).coerceIn(0.10f, 0.60f)
    // Phase 10 audit fix: reduced transparency always wins — Translucent falls
    // back to the complete-opaque paint (REFRACTIVE already self-downgrades
    // inside GlassSurface/GlassPuck).
    val effectiveMaterial = if (LocalReduceTransparency.current && material == DockMaterial.TRANSLUCENT) {
        DockMaterial.OPAQUE
    } else {
        material
    }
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
            targetValue = dockPuckLeftDp(dockVisualSlotIndex(selectedIndex), slotWidth.value, maxWidth.value).dp,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-x",
        )
        val puckAlpha by animateFloatAsState(
            targetValue = if (selectedHub == null) 0f else 1f,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-alpha",
        )
        // Scroll morph: bar shrinks from full width to a 56dp circle anchored
        // at the right end (slots squish toward that edge and fade, + arrives).
        val morphFraction = collapseFraction.coerceIn(0f, 1f)
        val fullWidthDp = maxWidth
        val barWidth = dockMorphBarWidthDp(fullWidthDp.value, collapseFraction).dp
        val barHeight = dockMorphBarHeightDp(collapseFraction).dp
        val slotsAlpha = dockSlotsAlpha(collapseFraction)
        val plusAlpha = dockPlusAlpha(collapseFraction)
        Box(Modifier.fillMaxSize()) {
          Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(barWidth)
                .height(barHeight),
          ) {
            // Dock container paint by material.
            when (effectiveMaterial) {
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
                                highlight = { Highlight(width = (glassPrefs.rimDp * 0.5f).dp) },
                                effects = {
                                    vibrancy()
                                    blur(translucentBlurPx)
                                },
                                onDrawSurface = { drawRect(scheme.surface.copy(alpha = translucentAlpha)) },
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
                // Keep the puck visually parked as the bar's left edge travels
                // right during the morph: compensate by the width already shed.
                .offset(
                    x = puckX - (fullWidthDp - barWidth),
                    y = (4f + (2f - 4f) * morphFraction).dp,
                )
                .width(74.dp)
                .height(52.dp)
                .alpha(puckAlpha * slotsAlpha)
            when (effectiveMaterial) {
                DockMaterial.REFRACTIVE -> GlassPuck(backdrop = backdrop, modifier = puckModifier) {}
                DockMaterial.TRANSLUCENT -> Box(
                    puckModifier
                        .clip(Capsule())
                        .background(colors.accent.copy(alpha = translucentPuckAlpha))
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
                    .fillMaxSize()
                    .alpha(slotsAlpha)
                    .graphicsLayer {
                        // Squish toward the right edge the bar collapses into,
                        // so the slots read as sucked into the + rather than
                        // merely fading in place.
                        transformOrigin = TransformOrigin(1f, 0.5f)
                        val squishX = 1f - 0.22f * morphFraction
                        val squishY = 1f - 0.10f * morphFraction
                        scaleX = squishX
                        scaleY = squishY
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (slot in 0 until DOCK_SLOT_COUNT) {
                    if (slot > 0) Spacer(Modifier.width(2.dp))
                    if (slot == DOCK_CENTER_SLOT) {
                        // Centre + : the only add affordance (opens the fused
                        // QuickAdd sheet). Accent-gradient circle in its slot.
                        Pressable(
                            onClick = onCenterPlusClick,
                            enabled = morphFraction < 0.4f,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(colors.accentStrong, colors.accent),
                                        ),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "Add",
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    } else {
                        val hub = Hubs.all[if (slot < DOCK_CENTER_SLOT) slot else slot - 1]
                        val selected = hub == selectedHub
                        val tint = if (selected) capsuleColor else idleColor
                        Pressable(
                            onClick = { onHubTap(hub) },
                            // Slots are gone (and unclickable) once the morph passes ~40%.
                            enabled = morphFraction < 0.4f,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .semantics { this.selected = selected },
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    hubIcon(hub, selected),
                                    contentDescription = DockGraph.label(hub),
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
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
            // Collapsed + : fades/scales in as the slots leave. Tap is a
            // placeholder for now (its feature lands later) — no haptic, and
            // disabled until fully arrived so mid-morph taps can't fire it.
            if (plusAlpha > 0f) {
                Pressable(
                    onClick = onCollapsedPlusClick,
                    enabled = plusAlpha > 0.5f,
                    haptics = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(plusAlpha)
                        .graphicsLayer {
                            val plusScale = 0.7f + 0.3f * plusAlpha
                            scaleX = plusScale
                            scaleY = plusScale
                        },
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = "Add",
                        tint = capsuleColor,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
          } // morphing bar
        }
    }
}

/**
 * Munim edge lines + pull-to-open (UI_POLISH §4): 4dp-default gradient lines flush
 * with both screen edges, floating just above the dock (bottom offset = dock
 * bottom pad 12dp + dock height 60dp + 8dp gap) so they read as their own
 * affordance instead of dock extensions (user thickness/height/edges in Settings → Munim).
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
            .padding(bottom = 80.dp),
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
                            }
                            // No consume on plain taps: the 12dp edge strips overlay the
                            // first/last dock slots, and consuming the down event here
                            // cancelled their Pressable taps (dead first/last slots).
                        }
                    },
            ) {
                Box(
                    Modifier
                        .align(if (side == "left") Alignment.BottomStart else Alignment.BottomEnd)
                        .width(thicknessDp.dp)
                        .height(lineHeight)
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
                    .height(lineHeight)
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
            // Container already pads to the float-above-dock baseline; centre the bar on the line zone.
            val barBottom = (lineHeight / 2 - thickDp / 2).coerceAtLeast(0.dp)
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
                    .padding(bottom = lineHeight + 14.dp)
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
