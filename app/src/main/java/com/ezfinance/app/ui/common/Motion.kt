package com.ezfinance.app.ui.common

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** Non-zero so no finite or infinite repeatable spec can receive a 0 duration. */
const val REDUCED_MOTION_DURATION_MS = 1

/** The only approved durations, from DESIGN.md §1.4. */
enum class MotionTransition(val millis: Int) {
    HOVER(140),
    TAB(220),
    SIDEBAR(300),
}

/** Pure policy: unit-testable without Compose, and the single source of motion timings. */
fun motionDuration(transition: MotionTransition, reduceMotion: Boolean): Int =
    if (reduceMotion) 0 else transition.millis

/** Critically damped by default; reduced motion uses a near-instant cross-fade instead of a spring. */
fun <T> motionSpec(reduceMotion: Boolean): FiniteAnimationSpec<T> = when {
    reduceMotion -> tween(durationMillis = REDUCED_MOTION_DURATION_MS)
    else -> spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
}

/** Momentum gestures may use a slight bounce, never a default overshoot. */
fun <T> momentumSpec(): FiniteAnimationSpec<T> =
    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
