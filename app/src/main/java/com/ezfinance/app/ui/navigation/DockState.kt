package com.ezfinance.app.ui.navigation

/** Hub identities are distinct from nav routes: a hub groups several routes. */
object Hubs {
    const val DASHBOARD = "dashboard"
    const val FINANCE = "finance"
    const val LEDGER = "ledger"
    const val SPLITEE = "splitee"
    val all = listOf(DASHBOARD, FINANCE, LEDGER, SPLITEE)
}

/** Visual dock layout: 5 equal columns — [Home] [Finance] [+ centre] [Ledger] [Splitee]. */
const val DOCK_SLOT_COUNT = 5
const val DOCK_CENTER_SLOT = 2

/** Hub index (0..3) → visual slot index (0..4), skipping the centre + slot. Pure, JVM-testable. */
fun dockVisualSlotIndex(hubIndex: Int): Int =
    if (hubIndex < DOCK_CENTER_SLOT) hubIndex else hubIndex + 1

data class HubPage(val label: String, val route: String)

/**
 * Fixed-slot dock graph (2026-12-11 plan, supersedes the morphing dock;
 * centre-+ revision per user direction): four labelled hub slots around a
 * centre + action slot (not a route), no expansion: tapping a hub navigates
 * to its root page, and the selector bar under the header lists the hub's
 * pages. Inbox lives behind the header buttons (with Review — same page for
 * now, diverging later); Settings behind the header gear; Import/Export
 * stay utility routes from Reports.
 * Pure helpers, no Compose dependency — JVM-testable.
 */
object DockGraph {
    val labels = mapOf(
        Hubs.DASHBOARD to "Home",
        Hubs.FINANCE to "Finance",
        Hubs.LEDGER to "Ledger",
        Hubs.SPLITEE to "Splitee",
    )

    val roots = mapOf(
        Hubs.DASHBOARD to Routes.OVERVIEW,
        Hubs.FINANCE to Routes.TRANSACTIONS,
        Hubs.LEDGER to Routes.LEDGER,
        Hubs.SPLITEE to Routes.GROUPS,
    )

    val pages: Map<String, List<HubPage>> = mapOf(
        Hubs.DASHBOARD to listOf(
            HubPage("Overview", Routes.OVERVIEW),
            HubPage("Analytics", Routes.ANALYTICS),
            HubPage("Reports", Routes.REPORTS),
            HubPage("History", Routes.HISTORY),
        ),
        Hubs.FINANCE to listOf(
            HubPage("Transactions", Routes.TRANSACTIONS),
            HubPage("Accounts", Routes.ACCOUNTS),
            HubPage("Budget", Routes.BUDGET),
            HubPage("Goals", Routes.GOALS),
        ),
        Hubs.LEDGER to listOf(
            HubPage("Ledger", Routes.LEDGER),
            HubPage("Contacts", Routes.CONTACTS),
            HubPage("Bills", Routes.BILLS),
        ),
        Hubs.SPLITEE to listOf(
            HubPage("Groups", Routes.GROUPS),
            HubPage("Activity", Routes.SPLITEE_ACTIVITY),
        ),
    )

    fun label(hub: String): String = labels[hub].orEmpty()

    fun root(hub: String): String = roots[hub] ?: Routes.OVERVIEW

    /** Null for non-hub routes (Settings, Notifications, Import, Export). */
    fun hubFor(route: String): String? = pages.entries.firstOrNull { (_, entries) ->
        entries.any { it.route == route }
    }?.key

    fun pageLabel(route: String): String? = pages.values.flatten().firstOrNull { it.route == route }?.label
}

/**
 * Dock puck left edge (dp) relative to the dock's outer box: centred on its slot,
 * but at the first/last slots the overflow shifts inward so at least 2dp of space
 * always remains between the puck and the dock's inner edge (UI_POLISH step 12).
 * Dock geometry: 6dp padding, 2dp slot gaps, 1dp border (outer offset 7dp first slot).
 */
fun dockPuckLeftDp(
    index: Int,
    slotWidthDp: Float,
    dockWidthDp: Float,
    puckWidthDp: Float = 74f,
    gapDp: Float = 2f,
    firstSlotLeftDp: Float = 7f,
    minInnerMarginDp: Float = 2f,
): Float {
    val centered = firstSlotLeftDp + index * (slotWidthDp + gapDp) + (slotWidthDp - puckWidthDp) / 2f
    val maxLeft = (dockWidthDp - 1f - minInnerMarginDp - puckWidthDp).coerceAtLeast(1f + minInnerMarginDp)
    return centered.coerceIn(1f + minInnerMarginDp, maxLeft)
}
