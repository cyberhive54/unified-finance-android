package com.ezfinance.app.ui.navigation

/**
 * Top-level destinations. One NavHost, one back stack. The dock has five fixed
 * hub slots (see [DockGraph]); Settings is reached from the header gear and
 * Notifications from the header bell — neither is a dock slot. Import/Export
 * are utility routes reached from Reports, never from the dock or selector bar.
 */
object Routes {
    const val OVERVIEW = "overview"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"

    /** Settings sub-screens (step 35): tap-through pages under the settings root. */
    const val SETTINGS_PROFILE = "settings/profile"
    const val SETTINGS_APPEARANCE = "settings/appearance"
    const val SETTINGS_FORMATTING = "settings/formatting"
    const val SETTINGS_SETUP = "settings/setup"
    const val SETTINGS_SOUND = "settings/sound-haptics"
    const val SETTINGS_DOCK = "settings/dock"
    const val SETTINGS_CATEGORIES = "settings/categories"
    const val SETTINGS_PRIORITIES = "settings/priorities"
    const val SETTINGS_EXCHANGE = "settings/exchange"
    const val SETTINGS_NOTIFICATIONS = "settings/notifications"
    const val SETTINGS_IMPORT = "settings/import"
    const val SETTINGS_EXPORT_BACKUP = "settings/export-backup"
    const val SETTINGS_AUTOCAPTURE = "settings/autocapture"
    const val SETTINGS_MUNIM = "settings/munim"
    const val SETTINGS_SECURITY = "settings/security"
    const val SETTINGS_PRIVACY = "settings/privacy"
    const val SETTINGS_PERMISSIONS = "settings/permissions"
    const val SETTINGS_HELP = "settings/help"
    const val SETTINGS_REQUEST = "settings/request"
    const val SETTINGS_ABOUT = "settings/about"
    const val SETTINGS_UPDATES = "settings/updates"
    const val SETTINGS_POLICY = "settings/privacy-policy"
    const val SETTINGS_LICENCES = "settings/licences"

    const val BUDGET = "budget"
    const val GOALS = "goals"
    const val ANALYTICS = "analytics"
    const val REPORTS = "reports"
    const val LEDGER = "ledger"
    const val CONTACTS = "contacts"
    const val BILLS = "bills"

    const val GROUP_DETAIL = "group_detail/{groupId}"
    const val INBOX = "inbox"
    const val NOTIFICATIONS = "notifications"
    const val HISTORY = "history"
    const val SPLITEE_ACTIVITY = "splitee_activity"

    /** Utility screens are reachable from module actions, not the dock. */
    const val IMPORT = "import"
    const val EXPORT = "export"

    /** Dock hub roots (centre + is an action, not a route); selection via [DockGraph]. */
    val bottomTabs: List<String> = listOf(OVERVIEW, TRANSACTIONS, LEDGER, GROUPS)

    /** Every destination registered in the NavHost (utilities excluded). */
    val all: List<String> = listOf(
        OVERVIEW, ANALYTICS, REPORTS, HISTORY,
        TRANSACTIONS, ACCOUNTS, BUDGET, GOALS,
        LEDGER, CONTACTS, BILLS,
        GROUPS, SPLITEE_ACTIVITY,
        INBOX, NOTIFICATIONS, SETTINGS,
    )

    fun label(route: String): String = when (route) {
        OVERVIEW -> "Overview"
        TRANSACTIONS -> "Transactions"
        ACCOUNTS -> "Accounts"
        GROUPS -> "Groups"
        SETTINGS -> "Settings"
        SETTINGS_PROFILE -> "Profile"
        SETTINGS_APPEARANCE -> "Appearance"
        SETTINGS_FORMATTING -> "Formatting"
        SETTINGS_SETUP -> "Setup"
        SETTINGS_SOUND -> "Sound & Haptics"
        SETTINGS_DOCK -> "Dock"
        SETTINGS_CATEGORIES -> "Categories"
        SETTINGS_PRIORITIES -> "Priorities"
        SETTINGS_EXCHANGE -> "Exchange rates"
        SETTINGS_NOTIFICATIONS -> "Notifications"
        SETTINGS_IMPORT -> "Import"
        SETTINGS_EXPORT_BACKUP -> "Export & Backup"
        SETTINGS_AUTOCAPTURE -> "AutoCapture"
        SETTINGS_MUNIM -> "Munim"
        SETTINGS_SECURITY -> "Security"
        SETTINGS_PRIVACY -> "Privacy & Lock"
        SETTINGS_PERMISSIONS -> "Permissions"
        SETTINGS_HELP -> "Help Centre"
        SETTINGS_REQUEST -> "Request Centre"
        SETTINGS_ABOUT -> "About"
        SETTINGS_UPDATES -> "Updates"
        SETTINGS_POLICY -> "Privacy Policy"
        SETTINGS_LICENCES -> "Licences"
        BUDGET -> "Budget"
        GOALS -> "Goals"
        ANALYTICS -> "Analytics"
        REPORTS -> "Reports"
        LEDGER -> "Ledger"
        CONTACTS -> "Contacts"
        BILLS -> "Bills"
        INBOX -> "Inbox"
        NOTIFICATIONS -> "Notifications"
        HISTORY -> "History"
        SPLITEE_ACTIVITY -> "Activity"
        IMPORT -> "Import"
        EXPORT -> "Export"
        else -> "Overview"
    }
}

/** Pure route-graph helpers: JVM-testable without a Compose nav controller. */
fun tabIndex(route: String): Int = Routes.all.indexOf(route).takeIf { it >= 0 } ?: 0

fun routeAt(index: Int): String = Routes.all.getOrElse(index) { Routes.OVERVIEW }

fun groupDetailRoute(groupId: String): String = "group_detail/$groupId"

/** Resolve a nav pattern with arguments to its hub page route (detail -> Groups). */
fun hubRouteFor(current: String): String =
    if (current.startsWith("group_detail/")) Routes.GROUPS else current

/** Settings root and every sub-screen: no dock, glass-back header (step 35). */
fun isSettingsRoute(route: String): Boolean =
    route == Routes.SETTINGS || route.startsWith("settings/")

/** One-path navigation: destinations inside the graph navigate, others stay put. */
fun singlePathNavigate(current: String, target: String): String =
    if (target != current && (target in Routes.all || isSettingsRoute(target))) target else current
