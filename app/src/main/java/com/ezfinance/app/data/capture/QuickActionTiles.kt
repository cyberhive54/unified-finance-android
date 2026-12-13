package com.ezfinance.app.data.capture

/**
 * Quick actions menu tiles for the fused QuickAdd sheet (centre dock +).
 * Order and seeding mirror the approved `quickactions.html` mock: tiles with
 * an empty seed only bias the parser's kind/segment; tiles with a seed put
 * that text in the box so the Hinglish parser can take over as the user types.
 */
enum class QuickActionTile(val title: String, val sub: String, val seed: String) {
    SPENT("I spent", "Expense", ""),
    EARNED("I earned", "Income", ""),
    SPLIT("Split a bill", "Group expense", "split "),
    SETTLE("Settle up", "Pay or get paid", "settled "),
    SENT("I sent", "You gave · Ledger", ""),
    RECEIVED("I received", "You got · Ledger", ""),
    TRANSFER("Transfer", "Between accounts", "transfer "),
    GOAL("Goal", "Add to savings", "bike fund me "),
}

/** Kind/segment bias applied to the main card when a tile is tapped; null = parser decides. */
data class TileBias(val kind: CaptureKind?, val segLabel: String?)

fun tileBias(tile: QuickActionTile): TileBias? = when (tile) {
    QuickActionTile.SPENT -> TileBias(CaptureKind.EXPENSE, "out")
    QuickActionTile.EARNED -> TileBias(CaptureKind.INCOME, "in")
    QuickActionTile.SENT -> TileBias(CaptureKind.LEDGER, "gave")
    QuickActionTile.RECEIVED -> TileBias(CaptureKind.LEDGER, "got")
    else -> null
}

/** Management surfaces reachable from the strip under the tiles (real create/edit cards). */
enum class ManageKind { CATEGORIES, PRIORITIES, BUDGETS, GOALS }
