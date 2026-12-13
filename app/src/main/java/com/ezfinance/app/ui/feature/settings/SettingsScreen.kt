package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.CapturePreferences
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.common.formatPreferencesOf
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.kyant.shapes.Capsule
import java.util.Locale

/**
 * Settings main list (step 35): search on top (sections + items inside them),
 * sticky group selector, grouped rows with live summaries, sign out at the foot.
 * No dock on any settings screen — AppNavHost suppresses it for settings routes.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    val context = LocalContext.current
    val capturePrefs = remember(context) { CapturePrefs(context) }
    val capture by capturePrefs.preferences.collectAsState(CapturePreferences())

    val format = formatPreferencesOf(state.theme)
    val dockLabel = parseDockMaterial(state.theme.dockMaterial).label
    val thickness = state.theme.munimEdgeThicknessDp.let {
        if (it == it.toInt().toFloat()) it.toInt().toString() else "%.1f".format(Locale.US, it)
    }
    val notificationsOff = listOf(
        state.notifications.expenses, state.notifications.settlements, state.notifications.comments,
        state.notifications.members, state.notifications.other,
    ).count { !it }

    fun subtitleFor(section: SettingsSectionDef): String = when (section.id) {
        "profile" -> when {
            state.profileName.isNotBlank() && state.profileEmail.isNotBlank() ->
                "${state.profileName} · ${state.profileEmail}"
            state.profileEmail.isNotBlank() -> state.profileEmail
            state.profileName.isNotBlank() -> state.profileName
            else -> "Name, photo and email"
        }
        "appearance" -> "${
            state.theme.palette.name.lowercase().replaceFirstChar { it.uppercase() }
        } · ${state.theme.mode.name.lowercase().replaceFirstChar { it.uppercase() }}"
        "formatting" -> "${format.defaultCurrency} · ${format.numberLocale} · ${format.timezone}"
        "setup" -> "Walk through first-run steps again"
        "sound" -> if (state.theme.hapticsEnabled) "Haptics on" else "Haptics off"
        "dock" -> "$dockLabel · glass blur ${state.theme.glassBlurPct}%"
        "import" -> "CSV wizard — personal, ledger or groups"
        "export-backup" -> "ZIP export · backup snapshot"
        "modules" -> "All modules on"
        "categories" -> state.categoryCount?.let { "$it categories" } ?: "Loading…"
        "priorities" -> state.priorityCount?.let { "$it priorities" } ?: "Loading…"
        "exchange" -> state.exchangeSummary ?: "Daily reference rates"
        "notifications" -> if (notificationsOff == 0) "All categories on" else "$notificationsOff categories off"
        "autocapture" -> "SMS scan ${yn(capture.smsBackfillEnabled)} · live SMS ${yn(capture.liveSmsEnabled)}"
        "munim" -> if (state.theme.munimEnabled) "On — edges ${thickness}dp × ${state.theme.munimEdgeHeightDp.toInt()}dp" else "Off — set up your AI key"
        "security" -> "Password · sign out"
        "privacy" -> "PIN lock · fingerprint · timeout"
        "permissions" -> permissionSummary(context)
        "help" -> "Guides and answers"
        "request" -> "Bugs and feature requests"
        "about" -> "Version ${com.ezfinance.app.BuildConfig.VERSION_NAME}"
        "updates" -> "Check for a newer build"
        "policy" -> "How your data is handled"
        "licences" -> "Third-party notices"
        else -> ""
    }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search settings…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search settings") },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = Capsule(),
                modifier = Modifier.fillMaxWidth(),
            )
            SelectorTrack(
                options = listOf("All") + SETTINGS_GROUPS,
                selected = group,
                onSelect = { group = it },
                label = { it },
                badgeFor = { null },
                modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
            )
        }

        if (query.isNotBlank()) {
            val results = searchSettings(query)
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item { SettingsGroupLabel("Locations") }
                if (results.isEmpty()) {
                    item {
                        Text(
                            "No settings match “${query.trim()}”.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item {
                        SettingsCardGroup {
                            results.forEachIndexed { index, result ->
                                if (index > 0) SettingsDivider()
                                val section = SETTINGS_SECTIONS.firstOrNull { it.title == result.sectionTitle }
                                SettingsNavRow(
                                    title = result.itemLabel ?: result.sectionTitle,
                                    subtitle = if (result.itemLabel != null) {
                                        "${result.sectionTitle} · ${section?.group.orEmpty()}"
                                    } else {
                                        section?.let { subtitleFor(it) }.orEmpty()
                                    },
                                    tile = { SectionTile(section?.id.orEmpty(), state.profileName) },
                                    onClick = { onOpenSection(result.route) },
                                )
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Search covers sections and items inside them. No merge with your financial data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            ) {
                SETTINGS_GROUPS
                    .filter { group == "All" || it == group }
                    .forEach { groupName ->
                        val sections = SETTINGS_SECTIONS.filter { it.group == groupName }
                        item(key = "label-$groupName") { SettingsGroupLabel(groupName) }
                        item(key = "group-$groupName") {
                            SettingsCardGroup {
                                sections.forEachIndexed { index, section ->
                                    if (index > 0) SettingsDivider()
                                    SettingsNavRow(
                                        title = section.title,
                                        subtitle = subtitleFor(section),
                                        tile = { SectionTile(section.id, state.profileName) },
                                        chipText = if (section.deferred) "Later" else null,
                                        onClick = if (section.deferred) null else { { onOpenSection(section.route) } },
                                    )
                                }
                            }
                        }
                    }
                if (group == "All") {
                    item(key = "signout") {
                        SettingsSignOutRow(onClick = viewModel::signOut)
                    }
                }
            }
        }
    }
}

private fun yn(on: Boolean): String = if (on) "on" else "off"

/** Row tiles: verified core icons where the boilerplate had glyphs, monograms elsewhere. */
@Composable
private fun SectionTile(sectionId: String, profileName: String) {
    when (sectionId) {
        "profile" -> SettingsTextTile(profileInitials(profileName.ifBlank { "Profile" }))
        "appearance" -> SettingsTextTile("Ap")
        "formatting" -> SettingsTextTile("Aa")
        "setup" -> SettingsTextTile("Su")
        "sound" -> SettingsTextTile("So")
        "dock" -> SettingsIconTile(Icons.AutoMirrored.Filled.List, "Dock")
        "modules" -> SettingsTextTile("Mo")
        "categories" -> SettingsTextTile("Ct")
        "priorities" -> SettingsTextTile("Pi")
        "exchange" -> SettingsTextTile("Fx")
        "import" -> SettingsTextTile("Im")
        "export-backup" -> SettingsTextTile("Ex")
        "notifications" -> SettingsIconTile(Icons.Filled.Notifications, "Notifications")
        "autocapture" -> SettingsIconTile(Icons.Filled.Search, "AutoCapture")
        "munim" -> SettingsIconTile(Icons.Filled.Star, "Munim")
        "security" -> SettingsIconTile(Icons.Filled.Lock, "Security")
        "privacy" -> SettingsTextTile("Pv")
        "permissions" -> SettingsTextTile("Pm")
        "help" -> SettingsTextTile("He")
        "request" -> SettingsTextTile("Rq")
        "about" -> SettingsTextTile("Ab")
        "updates" -> SettingsTextTile("Up")
        "policy" -> SettingsTextTile("Po")
        "licences" -> SettingsTextTile("Li")
        else -> SettingsTextTile("EZ")
    }
}
