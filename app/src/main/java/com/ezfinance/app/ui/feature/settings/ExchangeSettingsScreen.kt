package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatDateIso
import java.time.LocalDate
import java.util.Locale

/** Exchange rates sub-screen (step 35): Frankfurter refresh, manual override, cache. */
@Composable
fun ExchangeSettingsScreen(viewModel: ExchangeViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val formatPrefs = LocalFormatPreferences.current
    var from by remember { mutableStateOf("USD") }
    var to by remember { mutableStateOf(formatPrefs.defaultCurrency) }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var rate by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val sound = rememberFeedbackSound()
    LaunchedEffect(state.error, state.message) {
        if (state.error != null) sound(FeedbackSound.Error)
        if (state.message != null) sound(FeedbackSound.Success)
    }

    SettingsList(modifier) {
        item {
            Text(
                "Source: Frankfurter (frankfurter.dev) — free, no quota. Manual rates always win for the same pair and date.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.error?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            }
        }
        state.message?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
        }
        item {
            EZButton(
                if (state.isRefreshing) "Refreshing…" else "Refresh daily rates",
                onClick = viewModel::refresh,
                enabled = !state.isRefreshing,
            )
        }
        item {
            Column {
                SettingsGroupLabel("Manual rate")
                SettingsInsetCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth()) {
                        BoxField(modifier = Modifier.weight(1f)) {
                            EZField("From", from, { from = it })
                        }
                        Spacer(Modifier.width(8.dp))
                        BoxField(modifier = Modifier.weight(1f)) {
                            EZField("To", to, { to = it })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    EZField("Date (yyyy-MM-dd)", date, { date = it })
                    Spacer(Modifier.height(10.dp))
                    EZField("Rate", rate, { rate = it })
                    localError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    EZButton(
                        "Save manual rate",
                        onClick = {
                            val parsed = rate.trim().toDoubleOrNull()
                            val problem = when {
                                parsed == null -> "Enter a positive rate."
                                runCatching { LocalDate.parse(date.trim()) }.isFailure ->
                                    "Choose the date this rate applies to."
                                else -> null
                            }
                            if (problem != null) {
                                localError = problem
                                sound(FeedbackSound.Error)
                            } else {
                                localError = null
                                viewModel.saveManual(from, to, date.trim(), parsed ?: 0.0)
                            }
                        },
                        enabled = !state.isSaving,
                    )
                }
            }
        }
        item {
            Column {
                SettingsGroupLabel("Cached exchange rates")
                if (state.isLoading) {
                    Text(
                        "Loading rates…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (state.rates.isEmpty()) {
                    Text(
                        "No cached rates yet. Refresh to fetch today's rates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    SettingsCardGroup {
                        state.rates.take(15).forEachIndexed { index, row ->
                            if (index > 0) SettingsDivider()
                            SettingsNavRow(
                                title = "${row.fromCurrency} → ${row.toCurrency}",
                                subtitle = "${formatDateIso(row.asOf, formatPrefs)} · ${String.format(Locale.US, "%.4f", row.rate)}",
                                tile = { SettingsTextTile("Ex") },
                                chipText = if (row.source == "frankfurter") "Frankfurter" else "Manual",
                                onClick = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxField(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) { content() }
}
