package com.ezfinance.app.data.munim

/**
 * Pure Munim edge-pull math (UI_POLISH steps 29–31): progress toward the halfway
 * activation point, dotted-line thickness growth (setting → 12dp max at halfway),
 * and the progressive instruction stage shown while pulling.
 */

/** 0 at the edge, 1 at (or past) the halfway line of the screen. */
fun pullProgress(distancePx: Float, screenWidthPx: Float): Float {
    if (screenWidthPx <= 0f) return 0f
    return (distancePx / (screenWidthPx / 2f)).coerceIn(0f, 1f)
}

fun pullCrossedHalfway(distancePx: Float, screenWidthPx: Float): Boolean =
    screenWidthPx > 0f && distancePx >= screenWidthPx / 2f

/** Dotted stretch thickness: starts at the setting, grows to the 12dp cap at halfway. */
fun stretchThicknessDp(settingThicknessDp: Float, progress: Float): Float {
    val start = settingThicknessDp.coerceIn(2f, 10f)
    val max = maxOf(12f, start)
    return start + (max - start) * progress.coerceIn(0f, 1f)
}

/** 0 idle, 1 pull started, 2 pulling toward halfway, 3 crossed (release to open). */
fun pullHintStage(distancePx: Float, screenWidthPx: Float): Int {
    if (distancePx <= 0f) return 0
    return when {
        pullCrossedHalfway(distancePx, screenWidthPx) -> 3
        pullProgress(distancePx, screenWidthPx) < 0.12f -> 1
        else -> 2
    }
}

fun pullHintText(stage: Int): String = when (stage) {
    1 -> "Pull to open Munim"
    2 -> "Pull halfway to open…"
    3 -> "Release to open Munim"
    else -> ""
}
