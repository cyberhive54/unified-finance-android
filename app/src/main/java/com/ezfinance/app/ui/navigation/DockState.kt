package com.ezfinance.app.ui.navigation

/** Hub identities are distinct from nav routes: a hub groups several routes. */
object Hubs {
    const val DASHBOARD = "dashboard"
    const val FINANCE = "finance"
    const val LEDGER = "ledger"
    const val SPLITEE = "splitee"
    const val SETTINGS = "settings"
    val all = listOf(DASHBOARD, FINANCE, LEDGER, SPLITEE, SETTINGS)
}

data class HubPage(val label: String, val route: String)

data class DockUiState(
    val selectedHub: String? = null,
    val panelOpen: Boolean = false,
)

/** Pure navigation graph for the hybrid dock; no Compose dependency. */
object DockGraph {
    val labels = mapOf(
        Hubs.DASHBOARD to "Dashboard",
        Hubs.FINANCE to "Finance",
        Hubs.LEDGER to "Ledger",
        Hubs.SPLITEE to "Splitee",
        Hubs.SETTINGS to "Settings",
    )

    val roots = mapOf(
        Hubs.DASHBOARD to Routes.OVERVIEW,
        Hubs.FINANCE to Routes.TRANSACTIONS,
        Hubs.LEDGER to Routes.LEDGER,
        Hubs.SPLITEE to Routes.GROUPS,
        Hubs.SETTINGS to Routes.SETTINGS,
    )

    val pages: Map<String, List<HubPage>> = mapOf(
        Hubs.DASHBOARD to listOf(
            HubPage("Overview", Routes.OVERVIEW),
            HubPage("Analytics", Routes.ANALYTICS),
            HubPage("Reports", Routes.REPORTS),
        ),
        Hubs.FINANCE to listOf(
            HubPage("Transactions", Routes.TRANSACTIONS),
            HubPage("Accounts", Routes.ACCOUNTS),
            HubPage("Budget", Routes.BUDGET),
            HubPage("Goals", Routes.GOALS),
            HubPage("Import CSV", Routes.IMPORT),
            HubPage("Export ZIP", Routes.EXPORT),
        ),
        Hubs.LEDGER to listOf(
            HubPage("Ledger", Routes.LEDGER),
            HubPage("Contacts", Routes.CONTACTS),
            HubPage("Bills", Routes.BILLS),
            HubPage("Import CSV", Routes.IMPORT),
        ),
        Hubs.SPLITEE to listOf(HubPage("Groups", Routes.GROUPS)),
        Hubs.SETTINGS to emptyList(),
    )

    fun label(hub: String): String = labels[hub].orEmpty()

    fun root(hub: String): String = roots[hub] ?: Routes.OVERVIEW

    /** Utility routes appear in more than one hub, so they do not identify a hub. */
    fun hubFor(route: String): String? = pages.entries.filter { (_, entries) ->
        entries.any { it.route == route }
    }.singleOrNull()?.key

    fun pageLabel(route: String): String? = pages.values.flatten().firstOrNull { it.route == route }?.label

    fun canGoBack(route: String, hub: String): Boolean = route != root(hub)
}

/** First tap selects/stretches, second tap toggles the panel; Settings never stretches. */
fun dockTap(state: DockUiState, hub: String): DockUiState = when {
    hub == Hubs.SETTINGS -> DockUiState(Hubs.SETTINGS, false)
    state.selectedHub == hub && state.panelOpen -> state.copy(panelOpen = false)
    state.selectedHub == hub -> state.copy(panelOpen = true)
    else -> DockUiState(hub, false)
}
