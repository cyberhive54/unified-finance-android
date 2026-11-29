package com.ezfinance.app.ui.navigation

/**
 * The 12 top-level destinations for slice 2. The phone app has one bottom bar
 * and one back stack; the seven extra modules live behind the Menu sheet.
 * Record tabs and deep sub-pages are deliberately absent — that is the web app's
 * document-tab metaphor, not the phone pattern.
 */
object Routes {
    const val OVERVIEW = "overview"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"

    const val BUDGET = "budget"
    const val GOALS = "goals"
    const val ANALYTICS = "analytics"
    const val REPORTS = "reports"
    const val LEDGER = "ledger"
    const val CONTACTS = "contacts"
    const val BILLS = "bills"

    /** Utility screens are reachable from module actions, not the dock. */
    const val IMPORT = "import"
    const val EXPORT = "export"

    /** Five dock slots; the first four are hubs whose pages live in DockGraph. */
    val bottomTabs: List<String> = listOf(OVERVIEW, TRANSACTIONS, LEDGER, GROUPS, SETTINGS)

    /** All module destinations reachable through a hub panel. */
    val menuTabs: List<String> = listOf(ACCOUNTS, BUDGET, GOALS, ANALYTICS, REPORTS, CONTACTS, BILLS)

    val all: List<String> = bottomTabs + menuTabs

    fun label(route: String): String = when (route) {
        OVERVIEW -> "Overview"
        TRANSACTIONS -> "Transactions"
        ACCOUNTS -> "Accounts"
        GROUPS -> "Groups"
        SETTINGS -> "Settings"
        BUDGET -> "Budget"
        GOALS -> "Goals"
        ANALYTICS -> "Analytics"
        REPORTS -> "Reports"
        LEDGER -> "Ledger"
        CONTACTS -> "Contacts"
        BILLS -> "Bills"
        IMPORT -> "Import"
        EXPORT -> "Export"
        else -> "Overview"
    }
}

/** Pure route-graph helpers: JVM-testable without a Compose nav controller. */
fun tabIndex(route: String): Int = Routes.all.indexOf(route).takeIf { it >= 0 } ?: 0

fun routeAt(index: Int): String = Routes.all.getOrElse(index) { Routes.OVERVIEW }

fun isMenuRoute(route: String): Boolean = route in Routes.menuTabs

/** Bottom-bar navigation always returns to Overview, preserving no second stack. */
fun singlePathNavigate(current: String, target: String): String =
    if (target in Routes.all && target != current) target else current
