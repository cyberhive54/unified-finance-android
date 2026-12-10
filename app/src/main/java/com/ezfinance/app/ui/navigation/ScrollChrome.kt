package com.ezfinance.app.ui.navigation

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Scroll position as one monotonic value: item index dominates pixel offset. */
fun scrollTotal(firstVisibleItemIndex: Int, firstVisibleItemScrollOffsetPx: Int): Long =
    firstVisibleItemIndex.toLong() * 10_000_000L + firstVisibleItemScrollOffsetPx.toLong()

data class ChromeScroll(val hidden: Boolean = false, val upwardPx: Int = 0)

/**
 * Pure dock-visibility reducer with hysteresis: hide only after roughly
 * [hideThresholdPx] of upward travel (toward the end of the list), show on any
 * downward travel, and always show at the top. Prevents dock flicker on
 * small scroll adjustments.
 */
fun nextChromeScroll(
    previous: ChromeScroll,
    previousTotal: Long,
    total: Long,
    hideThresholdPx: Int,
): ChromeScroll {
    if (total <= 0L) return ChromeScroll()
    val delta = total - previousTotal
    val threshold = hideThresholdPx.coerceAtLeast(1).toLong()
    return when {
        delta < 0L -> ChromeScroll()
        delta == 0L -> previous
        else -> {
            val upward = previous.upwardPx + delta
            ChromeScroll(
                hidden = previous.hidden || upward >= threshold,
                upwardPx = if (upward > Int.MAX_VALUE) Int.MAX_VALUE else upward.toInt(),
            )
        }
    }
}

/**
 * Per-screen chrome registration, hoisted into the scaffold: the visible
 * screen registers its main [LazyListState] (dock/FAB hide derives from it)
 * and optionally a contextual FAB. Registration is identity-guarded so
 * re-composition with the same values does not loop, and disposal clears only
 * the registrant's own values.
 */
class ScrollChromeState {
    var listState by mutableStateOf<LazyListState?>(null)
        private set
    var fabLabel by mutableStateOf<String?>(null)
        private set
    var fabAction by mutableStateOf<(() -> Unit)?>(null)
        private set

    private var fabToken = 0

    fun registerList(state: LazyListState) {
        if (listState !== state) listState = state
    }

    /** Returns a token identifying this registration for [clearFab]. */
    fun registerFab(label: String, action: () -> Unit): Int {
        if (fabLabel != label || fabAction !== action) {
            fabLabel = label
            fabAction = action
            fabToken++
        }
        return fabToken
    }

    fun clearFab(token: Int) {
        if (token == fabToken) {
            fabLabel = null
            fabAction = null
        }
    }

    fun clearFabIf(action: () -> Unit) {
        if (fabAction === action) {
            fabLabel = null
            fabAction = null
        }
    }
}

val LocalScrollChrome = compositionLocalOf<ScrollChromeState?> { null }

/**
 * Registers the calling screen's list state and contextual FAB with the
 * scaffold. Call from a screen composable; [fabLabel] null means no FAB.
 */
@Composable
fun RegisterScrollChrome(
    listState: LazyListState,
    fabLabel: String? = null,
    fabAction: (() -> Unit)? = null,
) {
    val chrome = LocalScrollChrome.current ?: return
    // Stable-identity wrapper: callers may pass a fresh lambda per recomposition.
    val updatedAction by androidx.compose.runtime.rememberUpdatedState(fabAction)
    val stableAction = androidx.compose.runtime.remember(chrome) {
        val action: () -> Unit = { updatedAction?.invoke() }
        action
    }
    val token = androidx.compose.runtime.remember(chrome) {
        androidx.compose.runtime.mutableIntStateOf(-1)
    }
    androidx.compose.runtime.SideEffect {
        chrome.registerList(listState)
        if (fabLabel != null && fabAction != null) {
            token.intValue = chrome.registerFab(fabLabel, stableAction)
        }
    }
    androidx.compose.runtime.DisposableEffect(chrome) {
        onDispose {
            if (token.intValue >= 0) chrome.clearFab(token.intValue)
        }
    }
}
