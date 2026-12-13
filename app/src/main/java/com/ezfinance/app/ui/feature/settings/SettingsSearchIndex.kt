package com.ezfinance.app.ui.feature.settings

import com.ezfinance.app.ui.navigation.Routes

/** One settings section: where it lives, its group, and the items inside it. */
data class SettingsSectionDef(
    val id: String,
    val title: String,
    val group: String,
    val route: String,
    val items: List<String> = emptyList(),
    /** Deferred sections are designed but not built yet (Modules). */
    val deferred: Boolean = false,
)

/** One search hit: a section, or an item inside a section (context = the section). */
data class SettingsSearchResult(
    val sectionTitle: String,
    val itemLabel: String?,
    val route: String,
)

const val SETTINGS_GROUP_PERSONALISATION = "Personalisation"
const val SETTINGS_GROUP_DATA = "Data"
const val SETTINGS_GROUP_CAPTURE = "Capture & AI"
const val SETTINGS_GROUP_ACCOUNT = "Account"
const val SETTINGS_GROUP_SUPPORT = "Support"

val SETTINGS_GROUPS = listOf(
    SETTINGS_GROUP_PERSONALISATION,
    SETTINGS_GROUP_DATA,
    SETTINGS_GROUP_CAPTURE,
    SETTINGS_GROUP_ACCOUNT,
    SETTINGS_GROUP_SUPPORT,
)

val SETTINGS_SECTIONS = listOf(
    SettingsSectionDef(
        "profile", "Profile", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_PROFILE,
        items = listOf("Profile photo", "Name", "Email"),
    ),
    SettingsSectionDef(
        "appearance", "Appearance", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_APPEARANCE,
        items = listOf("Theme", "Mode", "AMOLED", "Reduce motion", "Reduce transparency", "Density"),
    ),
    SettingsSectionDef(
        "formatting", "Formatting", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_FORMATTING,
        items = listOf("Display currency", "Number format", "Date format", "Week starts on", "Timezone"),
    ),
    SettingsSectionDef(
        "setup", "Setup", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_SETUP,
        items = listOf("Re-run setup", "First-run steps"),
    ),
    SettingsSectionDef(
        "sound", "Sound & Haptics", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_SOUND,
        items = listOf("Haptics", "Sounds", "Success sound", "Error sound"),
    ),
    SettingsSectionDef(
        "dock", "Dock", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_DOCK,
        items = listOf("Dock material", "Complete opaque", "Liquid opaque", "Transparent refracted", "Translucent", "Refraction", "Blur", "Rim", "Tint darkness"),
    ),
    SettingsSectionDef(
        "modules", "Modules", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS,
        items = listOf("Personal", "Ledger", "Groups"),
        deferred = true,
    ),
    SettingsSectionDef(
        "categories", "Categories", SETTINGS_GROUP_DATA, Routes.SETTINGS_CATEGORIES,
        items = listOf("Add category", "Expense", "Income", "Default"),
    ),
    SettingsSectionDef(
        "priorities", "Priorities", SETTINGS_GROUP_DATA, Routes.SETTINGS_PRIORITIES,
        items = listOf("Add custom priority", "Low", "Medium", "High", "Critical"),
    ),
    SettingsSectionDef(
        "exchange", "Exchange rates", SETTINGS_GROUP_DATA, Routes.SETTINGS_EXCHANGE,
        items = listOf("Refresh daily rates", "Manual rate", "Cached exchange rates", "Frankfurter"),
    ),
    SettingsSectionDef(
        "notifications", "Notifications", SETTINGS_GROUP_DATA, Routes.SETTINGS_NOTIFICATIONS,
        items = listOf("Expenses", "Settlements", "Comments", "Members", "Other"),
    ),
    SettingsSectionDef(
        "import", "Import", SETTINGS_GROUP_DATA, Routes.SETTINGS_IMPORT,
        items = listOf("Import CSV", "CSV wizard", "Personal", "Ledger", "Groups"),
    ),
    SettingsSectionDef(
        "export-backup", "Export & Backup", SETTINGS_GROUP_DATA, Routes.SETTINGS_EXPORT_BACKUP,
        items = listOf("Export ZIP", "Backup", "Auto-backup"),
    ),
    SettingsSectionDef(
        "autocapture", "AutoCapture", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_AUTOCAPTURE,
        items = listOf("SMS inbox scan", "Live SMS detection", "App notification detection"),
    ),
    SettingsSectionDef(
        "munim", "Munim", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_MUNIM,
        items = listOf("AI key", "BYOK", "Provider", "Enable Munim", "Left edge line", "Right edge line", "Line thickness", "Line height"),
    ),
    SettingsSectionDef(
        "security", "Security", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_SECURITY,
        items = listOf("Current password", "New password", "Sign out", "Reset link", "Delete account"),
    ),
    SettingsSectionDef(
        "privacy", "Privacy & Lock", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PRIVACY,
        items = listOf("PIN lock", "Change PIN", "Fingerprint", "Lock timeout", "Privacy Mode", "Hide balances", "Screenshots"),
    ),
    SettingsSectionDef(
        "permissions", "Permissions", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PERMISSIONS,
        items = listOf("Permissions", "SMS messages", "Microphone", "Notification access", "Notifications", "Fingerprint unlock", "Manifest"),
    ),
    SettingsSectionDef(
        "help", "Help Centre", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_HELP,
        items = listOf("FAQ", "Contact support"),
    ),
    SettingsSectionDef(
        "request", "Request Centre", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_REQUEST,
        items = listOf("Bug report", "Feature request", "Send request"),
    ),
    SettingsSectionDef(
        "about", "About", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_ABOUT,
        items = listOf("Version", "Privacy policy", "Licences"),
    ),
    SettingsSectionDef(
        "updates", "Updates", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_UPDATES,
        items = listOf("Check for updates", "Changelog"),
    ),
    SettingsSectionDef(
        "policy", "Privacy Policy", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_POLICY,
        items = listOf("Privacy policy", "Your data"),
    ),
    SettingsSectionDef(
        "licences", "Licences", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_LICENCES,
        items = listOf("Licences", "Apache", "MIT", "Third-party notices"),
    ),
)

/**
 * Search covers section titles and the items inside them. A section hit comes
 * first (item null); matching items follow with the section as context.
 * Deferred sections never produce hits.
 */
fun searchSettings(query: String): List<SettingsSearchResult> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return emptyList()
    val results = mutableListOf<SettingsSearchResult>()
    for (section in SETTINGS_SECTIONS) {
        if (section.deferred) continue
        if (section.title.lowercase().contains(needle)) {
            results += SettingsSearchResult(section.title, null, section.route)
        }
        for (item in section.items) {
            if (item.lowercase().contains(needle)) {
                results += SettingsSearchResult(section.title, item, section.route)
            }
        }
    }
    return results
}
