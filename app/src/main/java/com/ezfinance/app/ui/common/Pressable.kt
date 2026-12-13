package com.ezfinance.app.ui.common

import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.ezfinance.app.ui.theme.LocalHapticsEnabled
import com.ezfinance.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LONG_PRESS_MS = 500L

/**
 * Press feedback on touch-down (not release), a small spring settle and a haptic
 * tick on commit. The recogniser is observe-only: it never consumes a pointer,
 * and it bails if a child already consumed one, so inner buttons keep working.
 */
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    haptics: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    // Master haptics gate (Settings → Sound & Haptics) ANDs with the per-call flag.
    val hapticsMaster = LocalHapticsEnabled.current
    val commit = onClick
    val longCommit = onLongPress
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var longJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var longFiredState by remember { mutableStateOf(false) }
    // minSdk is 31, so VibratorManager (API 31+) is always available.
    val vibrator = remember {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?: context.getSystemService(Vibrator::class.java)
    }
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = motionSpec(LocalReduceMotion.current),
        label = "press-scale",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(enabled, onClick, haptics, onLongPress) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    longFiredState = false
                    var cancelled = false
                    longJob?.cancel()
                    if (onLongPress != null) {
                        longJob = scope.launch {
                            delay(LONG_PRESS_MS)
                            if (pressed && !longFiredState) {
                                longFiredState = true
                                if (haptics && hapticsMaster) {
                                    vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                                }
                                onLongPress.invoke()
                            }
                        }
                    }
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.any { it.isConsumed }) cancelled = true
                    } while (event.changes.any { it.pressed })
                    longJob?.cancel()
                    pressed = false
                    if (!cancelled && !longFiredState) {
                        if (haptics && hapticsMaster) {
                            vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                        }
                        onClick()
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) this[SemanticsProperties.Disabled] = Unit
                if (enabled) {
                    this[SemanticsActions.OnClick] = AccessibilityAction(label = null) {
                        commit()
                        true
                    }
                    if (longCommit != null) {
                        this[SemanticsActions.OnLongClick] = AccessibilityAction(label = "Long press") {
                            longCommit.invoke()
                            true
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}
