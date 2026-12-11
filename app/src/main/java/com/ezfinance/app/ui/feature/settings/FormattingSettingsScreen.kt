package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.NUMBER_LOCALE_CHOICES
import com.ezfinance.app.ui.common.formatAmount
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.formatPreferencesOf
import java.time.ZoneId
import java.util.Currency
import java.util.Locale

/** Formatting sub-screen (step 35): live applies everywhere via LocalFormatPreferences. */
@Composable
fun FormattingSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val prefs = formatPreferencesOf(state.theme)
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showTimezonePicker by remember { mutableStateOf(false) }

    fun update(p: FormatPreferences) = viewModel.setFormatPreferences(p)

    SettingsList(modifier) {
        item {
            Text(
                "How amounts and dates are displayed. Nothing stored is rewritten when you change these.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            EZCard(modifier = Modifier.fillMaxWidth()) {
                Text("Display currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                PickerBox(text = currencyLabel(prefs.defaultCurrency, prefs.numberLocale)) {
                    showCurrencyPicker = true
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Totals and reports convert to this. Each record keeps its own currency and its saved rate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Column {
                SettingsGroupLabel("Number format")
                EZPillRow(
                    options = NUMBER_LOCALE_CHOICES,
                    selected = prefs.numberLocale,
                    onSelect = { update(prefs.copy(numberLocale = it)) },
                    label = { choice -> formatAmount(123456.78, FormatPreferences(numberLocale = choice)) },
                )
            }
        }
        item {
            Column {
                SettingsGroupLabel("Date format")
                EZPillRow(
                    options = listOf("locale", "dmy", "mdy", "ymd"),
                    selected = prefs.dateFormat,
                    onSelect = { update(prefs.copy(dateFormat = it)) },
                    label = { choice ->
                        when (choice) {
                            "locale" -> "Auto"
                            "dmy" -> "31/01/2026"
                            "mdy" -> "01/31/2026"
                            else -> "2026-01-31"
                        }
                    },
                )
            }
        }
        item {
            Column {
                SettingsGroupLabel("Week starts on")
                EZSegmentedSelector(
                    options = listOf(1, 0),
                    selected = prefs.weekStart,
                    onSelect = { update(prefs.copy(weekStart = it)) },
                    label = { if (it == 1) "Monday" else "Sunday" },
                )
            }
        }
        item {
            Column {
                SettingsGroupLabel("Timezone")
                PickerBox(text = prefs.timezone) { showTimezonePicker = true }
            }
        }
        item {
            Column {
                SettingsGroupLabel("Preview")
                EZCard(modifier = Modifier.fillMaxWidth()) {
                    val symbol = runCatching {
                        Currency.getInstance(prefs.defaultCurrency)
                            .getSymbol(Locale.forLanguageTag(prefs.numberLocale))
                    }.getOrDefault(prefs.defaultCurrency)
                    Text(
                        "$symbol${formatAmount(123456.78, prefs)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        formatDateIso("2026-01-31", prefs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            Column {
                EZButton("Re-run setup", onClick = {}, enabled = false)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Walks through first-run steps again. Existing records are kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("Later", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showCurrencyPicker) {
        val all = remember(prefs.numberLocale) {
            Currency.getAvailableCurrencies().sortedBy { it.currencyCode }
        }
        SearchPickerDialog(
            title = "Display currency",
            queryLabel = "Search currencies",
            initialQuery = prefs.defaultCurrency,
            items = all.map { it.currencyCode },
            itemLabel = { code -> currencyLabel(code, prefs.numberLocale) },
            onDismiss = { showCurrencyPicker = false },
            onSelect = { code ->
                update(prefs.copy(defaultCurrency = code))
                showCurrencyPicker = false
            },
        )
    }
    if (showTimezonePicker) {
        val systemZone = remember { ZoneId.systemDefault().id }
        val all = remember(systemZone) {
            (listOf(systemZone) + ZoneId.getAvailableZoneIds().filter { it != systemZone }).sortedWith(
                compareBy({ if (it == systemZone) 0 else 1 }, { it }),
            )
        }
        SearchPickerDialog(
            title = "Timezone",
            queryLabel = "Search timezones",
            initialQuery = prefs.timezone,
            items = all,
            itemLabel = { it },
            onDismiss = { showTimezonePicker = false },
            onSelect = { zone ->
                update(prefs.copy(timezone = zone))
                showTimezonePicker = false
            },
        )
    }
}

@Composable
private fun PickerBox(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun currencyLabel(code: String, numberLocale: String): String {
    val name = runCatching {
        Currency.getInstance(code).getDisplayName(Locale.forLanguageTag(numberLocale))
    }.getOrDefault(code)
    return if (name.equals(code, ignoreCase = true)) code else "$code — $name"
}

@Composable
private fun SearchPickerDialog(
    title: String,
    queryLabel: String,
    initialQuery: String,
    items: List<String>,
    itemLabel: (String) -> String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    val filtered = remember(query, items) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) items else items.filter {
            it.lowercase().contains(needle) || itemLabel(it).lowercase().contains(needle)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                EZField(queryLabel, query, { query = it })
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(360.dp).fillMaxWidth()) {
                    items(filtered) { item ->
                        Text(
                            itemLabel(item),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item) }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
