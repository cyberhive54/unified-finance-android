package com.ezfinance.app.ui.feature.analytics

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.common.GlassPill
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.AnalyticsResult
import com.ezfinance.app.data.repository.AnalyticsTokens
import com.ezfinance.app.data.repository.categorySlices
import com.ezfinance.app.ui.common.ChartPoint
import com.ezfinance.app.ui.common.ChartTable
import com.ezfinance.app.ui.common.CategoryDonut
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.HorizontalBars
import com.ezfinance.app.ui.common.TrendBars
import com.ezfinance.app.ui.common.TrendPoint
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.LocalAppColors

/** Tokens resolve against the current theme, so AMOLED/palette switches repaint every chart. */
@Composable
private fun analyticsColor(token: String): Color = when (token) {
    AnalyticsTokens.INCOME -> LocalAppColors.current.accent
    AnalyticsTokens.EXPENSES -> LocalAppColors.current.chartSecondary
    "success" -> LocalAppColors.current.success
    "warning" -> LocalAppColors.current.warning
    "destructive" -> LocalAppColors.current.destructive
    "accentStrong" -> LocalAppColors.current.accentStrong
    AnalyticsTokens.AXIS -> MaterialTheme.colorScheme.onSurfaceVariant
    AnalyticsTokens.GRID -> MaterialTheme.colorScheme.outline
    else -> LocalAppColors.current.accent
}

@Composable
private fun RowScope.Picker(label: String, options: List<String>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.weight(1f)) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(index); expanded = false })
            }
        }
    }
}

@Composable
private fun Delta(value: Double?, unit: String = "%") {
    val text = formatDelta(value, unit)
    if (text == null) {
        Text("No prior month to compare", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        val token = if (value != null && value >= 0) "success" else "destructive"
        Text(text, style = MaterialTheme.typography.labelSmall, color = analyticsColor(token))
    }
}

@Composable
private fun RowScope.KpiCell(label: String, value: String, delta: Double?, unit: String = "%") {
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Delta(delta, unit)
    }
}

@Composable
private fun KpiBand(kpis: AnalyticsKpis) {
    EZCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCell("Income", money("USD", kpis.income), kpis.deltas["income"])
            KpiCell("Expenses", money("USD", kpis.expenses), kpis.deltas["expenses"])
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCell("Savings rate", String.format(java.util.Locale.US, "%.1f%%", kpis.savingsRate), kpis.deltas["savingsRate"], "pp")
            KpiCell("Net", money("USD", kpis.net), kpis.deltas["net"])
        }
    }
}

@Composable
private fun ChartSection(title: String, points: List<ChartPoint>, showTable: Boolean, chart: @Composable () -> Unit) {
    EZCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (showTable) ChartTable(points) else chart()
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun TrendTable(result: AnalyticsResult) {
    result.monthly.forEach { point ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(point.month, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "in ${money("USD", point.income)} · out ${money("USD", point.expenses)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun AnalyticsScreen(viewModel: AnalyticsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val monthOptions = (1..12).map { monthLabel(it) }
            val selectedMonth = monthLabel(state.month)
            val years = yearOptions(state.result?.availableYears.orEmpty(), state.today.year, state.year)
            Picker(selectedMonth, monthOptions) { index -> viewModel.selectMonth(index + 1) }
            Picker(state.year.toString(), years.map { it.toString() }) { index -> viewModel.selectYear(years[index]) }
        }
        GlassPill(
            text = if (state.showTable) "Show charts" else "Show data table",
            selected = state.showTable,
            onClick = viewModel::toggleTable,
        )

        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.result == null -> {
                Text("Analytics could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                val result = state.result!!
                LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                    item { KpiBand(analyticsKpis(result)) }
                    item {
                        Text(
                            "Figures use stored USD snapshots · transfers excluded: ${result.transfers}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (result.unconverted > 0) {
                            Text(
                                "${result.unconverted} rows had no USD rate and were excluded — no 1:1 rate was assumed.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        if (state.showTable) {
                            EZCard {
                                Text("Monthly income and expenses", style = MaterialTheme.typography.titleMedium)
                                TrendTable(result)
                            }
                        } else {
                            EZCard {
                                Text("Income and expenses", style = MaterialTheme.typography.titleMedium)
                                TrendBars(result.monthly.map { TrendPoint(it.month, it.income, it.expenses) })
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    val categoryPoints = categorySlices(result.byCategory).map { ChartPoint(it.name, it.value) }
                    item {
                        ChartSection("Spending by category", categoryPoints, state.showTable) {
                            CategoryDonut(categoryPoints)
                        }
                    }
                    val accountPoints = result.byAccount.map { ChartPoint(it.name, it.value) }
                    item {
                        ChartSection("Spending by account (transfers excluded)", accountPoints, state.showTable) {
                            HorizontalBars(accountPoints)
                        }
                    }
                }
            }
        }
    }
}

