package com.ezfinance.app.ui.navigation

/**
 * The only top-level destinations in slice 1. Record tabs and deep sub-pages
 * are deliberately absent: the web app owns the document-tab metaphor, the
 * phone app uses one bottom bar and one back stack.
 */
object Routes {
    const val OVERVIEW = "overview"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"

    val all: List<String> = listOf(OVERVIEW, TRANSACTIONS, ACCOUNTS, GROUPS, SETTINGS)

    fun label(route: String): String = when (route) {
        OVERVIEW -> "Overview"
        TRANSACTIONS -> "Transactions"
        ACCOUNTS -> "Accounts"
        GROUPS -> "Groups"
        SETTINGS -> "Settings"
        else -> "Overview"
    }
}

/** Pure route-graph helpers: JVM-testable without a Compose nav controller. */
fun tabIndex(route: String): Int = Routes.all.indexOf(route).takeIf { it >= 0 } ?: 0

fun routeAt(index: Int): String = Routes.all.getOrElse(index) { Routes.OVERVIEW }

/** Bottom-bar navigation always returns to Overview, preserving no second stack. */
fun singlePathNavigate(current: String, target: String): String =
    if (target in Routes.all && target != current) target else current
