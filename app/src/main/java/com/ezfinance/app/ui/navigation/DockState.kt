package com.ezfinance.app.ui.navigation

/** Hub identities are distinct from nav routes: a hub groups several routes. */
object Hubs {
    const val DASHBOARD = "dashboard"
    const val FINANCE = "finance"
    const val LEDGER = "ledger"
    const val SPLITEE = "splitee"
    const val INBOX = "inbox"
    val all = listOf(DASHBOARD, FINANCE, LEDGER, SPLITEE, INBOX)
}

data class HubPage(val label: String, val route: String)

/**
 * Fixed-slot dock graph (2026-12-11 plan, supersedes the morphing dock).
 * Five labelled slots, no expansion: tapping a hub navigates to its root page,
 * and the selector bar under the header lists the hub's pages. Settings lives
 * behind the header gear; Import/Export stay utility routes from Reports.
 * Pure helpers, no Compose dependency — JVM-testable.
 */
object DockGraph {
    val labels = mapOf(
        Hubs.DASHBOARD to "Dashboard",
        Hubs.FINANCE to "Finance",
        Hubs.LEDGER to "Ledger",
        Hubs.SPLITEE to "Splitee",
        Hubs.INBOX to "Inbox",
    )

    val roots = mapOf(
        Hubs.DASHBOARD to Routes.OVERVIEW,
        Hubs.FINANCE to Routes.TRANSACTIONS,
        Hubs.LEDGER to Routes.LEDGER,
        Hubs.SPLITEE to Routes.GROUPS,
        Hubs.INBOX to Routes.INBOX,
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
        Hubs.INBOX to listOf(HubPage("Inbox", Routes.INBOX)),
    )

    fun label(hub: String): String = labels[hub].orEmpty()

    fun root(hub: String): String = roots[hub] ?: Routes.OVERVIEW

    /** Null for non-hub routes (Settings, Notifications, Import, Export). */
    fun hubFor(route: String): String? = pages.entries.firstOrNull { (_, entries) ->
        entries.any { it.route == route }
    }?.key

    fun pageLabel(route: String): String? = pages.values.flatten().firstOrNull { it.route == route }?.label
}
