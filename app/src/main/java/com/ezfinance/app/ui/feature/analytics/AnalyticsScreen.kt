package com.ezfinance.app.ui.feature.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.repository.AnalyticsCompactResult
import com.ezfinance.app.data.repository.CategorySpend
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MonthPickerDialog
import com.ezfinance.app.ui.common.MonthRow
import com.ezfinance.app.ui.common.monthShortLabel
import com.ezfinance.app.ui.common.monthYearLabel
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.common.symbolMoneySingle
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Compact cross-module Analytics (step 36): month pill + currency pill,
 * KPI strip, weekly trend, spending distribution and little per-module
 * summaries. Detailed insights live in each module's own screens.
 * No eye toggle here (user decision) — amounts always visible.
 */
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    onNavigate: (String) -> Unit,
    onOpenCategory: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var showPicker by remember { mutableStateOf(false) }
    var currencyOpen by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    val result = state.result

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp)) {
        MonthRow(
            month = state.month,
            currentMonth = currentMonth,
            onPrev = { viewModel.stepMonth(-1) },
            onNext = { viewModel.stepMonth(1) },
            onOpenPicker = { showPicker = true },
            right = {
                Box {
                    Box(
                        Modifier
                            .height(42.dp)
                            .clip(Capsule())
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule())
                            .clickable { currencyOpen = true }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                state.requestedCurrency,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalAppColors.current.accentStrong,
                            )
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Display currency",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    DropdownMenu(expanded = currencyOpen, onDismissRequest = { currencyOpen = false }) {
                        listOf("USD", "EUR", "GBP", "INR").forEach { currency ->
                            DropdownMenuItem(
                                text = { Text(currency) },
                                trailingIcon = if (currency == state.requestedCurrency) {
                                    { Text("✓", color = LocalAppColors.current.accentStrong, fontWeight = FontWeight.Bold) }
                                } else {
                                    null
                                },
                                onClick = {
                                    currencyOpen = false
                                    viewModel.selectCurrency(currency)
                                },
                            )
                        }
                    }
                }
            },
        )

        when {
            state.isLoading && result == null -> AnalyticsSkeleton()
            state.error != null && result == null ->
                EZErrorState(message = state.error!!, onRetry = viewModel::load)
            result == null -> {
                Text("Analytics could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                EZButton("Try again", viewModel::load)
            }
            else -> {
                val isEmpty = result.incomeUsd == 0.0 && result.expensesUsd == 0.0 && result.categories.isEmpty()
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp),
                ) {
                    if (state.isStale || state.isRefreshing) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when {
                                        state.isRefreshing -> "Refreshing…"
                                        state.refreshFailed -> "Couldn't refresh · showing cached data${state.updatedLabel?.let { " from $it" } ?: ""}"
                                        else -> "Showing cached data · updated ${state.updatedLabel ?: ""}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = viewModel::refresh, enabled = !state.isRefreshing) { Text("Refresh") }
                            }
                        }
                    }
                    item { KpiStripCard(result, prefs) }
                    item {
                        TrendCard(
                            result = result,
                            prefs = prefs,
                            selectedWeek = state.trendWeek,
                            isCurrentMonth = state.month == currentMonth,
                            today = today,
                            onSelectWeek = viewModel::selectWeek,
                            onInsights = { onNavigate(Routes.TRANSACTIONS) },
                        )
                    }
                    item { DistributionCard(result, prefs, isEmpty) { categoryId -> onOpenCategory(categoryId) } }
                    item { ModulesCard(result, prefs, onNavigate) }
                    val footnote = buildString {
                        append("Converted from stored USD snapshots to ${result.displayCurrency}.")
                        if (result.unconverted > 0) {
                            append(" ${result.unconverted} row${if (result.unconverted == 1) "" else "s"} had no USD rate and were excluded — no 1:1 rate was assumed.")
                        }
                    }
                    item {
                        Text(
                            footnote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        MonthPickerDialog(
            current = state.month,
            selectedDay = if (state.month == currentMonth) today.dayOfMonth else 1,
            today = today,
            weekStart = prefs.weekStart,
            numberLocale = prefs.numberLocale,
            onPick = { picked, _ ->
                showPicker = false
                viewModel.selectMonth(picked)
            },
            onDismiss = { showPicker = false },
        )
    }
}

private fun conv(result: AnalyticsCompactResult, prefs: FormatPreferences, usd: Double): String =
    symbolMoneySingle(result.displayCurrency, usd * result.displayRate, prefs)

private fun signedConv(result: AnalyticsCompactResult, prefs: FormatPreferences, usd: Double): String {
    val sign = if (usd < 0) "−" else "+"
    return sign + conv(result, prefs, kotlin.math.abs(usd))
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Column(content = { content() })
    }
}

@Composable
private fun CardLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 11.sp,
        letterSpacing = 0.12.em,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun KpiStripCard(result: AnalyticsCompactResult, prefs: FormatPreferences) {
    val colors = LocalAppColors.current
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCell(
                label = "Income",
                value = conv(result, prefs, result.incomeUsd),
                delta = result.dIncome,
                modifier = Modifier.weight(1f),
            )
            KpiCell(
                label = "Spent",
                value = conv(result, prefs, result.expensesUsd),
                delta = result.dExpenses,
                modifier = Modifier.weight(1f),
            )
            KpiCell(
                label = "Saved",
                value = "${"%.1f".format(Locale.US, result.savingsRate)}%",
                delta = result.dSavingsRatePp,
                unit = "pp",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KpiCell(label: String, value: String, delta: Double?, unit: String = "%", modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        val deltaText = formatDelta(delta, unit)
        if (deltaText == null) {
            Text(
                "No prior month to compare",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            val up = (delta ?: 0.0) >= 0
            Text(
                "${if (up) "▲" else "▼"} $deltaText vs last month",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (up) colors.success else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun TrendCard(
    result: AnalyticsCompactResult,
    prefs: FormatPreferences,
    selectedWeek: Int,
    isCurrentMonth: Boolean,
    today: LocalDate,
    onSelectWeek: (Int) -> Unit,
    onInsights: () -> Unit,
) {
    val colors = LocalAppColors.current
    val weeks = result.weeks
    val defaultWeek = if (isCurrentMonth) {
        minOf(weeks.lastIndex, (today.dayOfMonth - 1) / 7)
    } else {
        weeks.lastIndex
    }
    val selected = if (selectedWeek in weeks.indices) selectedWeek else defaultWeek
    val maxValue = weeks.maxOfOrNull { maxOf(it.incomeUsd, it.expensesUsd) } ?: 1.0
    val month = YearMonth.parse(result.month)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardLabel(
                "TREND · ${monthYearLabel(month, prefs).uppercase()}",
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onInsights) { Text("Insights ›") }
        }
        Text(
            "Avg ${conv(result, prefs, result.avgSpendPerDayUsd)} / day",
            fontSize = 21.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight(650),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendItem(colors.accent, "Income (${conv(result, prefs, result.incomeUsd)})")
            LegendItem(colors.chartSecondary ?: colors.accent, "Spent (${conv(result, prefs, result.expensesUsd)})")
        }
        Spacer(Modifier.height(12.dp))
        if (weeks.isEmpty() || weeks.all { it.incomeUsd == 0.0 && it.expensesUsd == 0.0 }) {
            Text(
                "No data for ${monthYearLabel(month, prefs)}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
                weeks.forEachIndexed { index, week ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .alpha(if (index == selected) 1f else 0.55f)
                            .clickable { onSelectWeek(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Box(
                                Modifier.size(width = 7.dp, height = barHeight(week.incomeUsd, maxValue))
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(colors.accent),
                            )
                            Spacer(Modifier.width(2.dp))
                            Box(
                                Modifier.size(width = 7.dp, height = barHeight(week.expensesUsd, maxValue))
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(colors.chartSecondary ?: colors.accent),
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                weeks.forEachIndexed { index, week ->
                    Text(
                        "W${week.index + 1}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (index == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val selWeek = weeks[selected]
            Box(
                Modifier.fillMaxWidth().padding(top = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "W${selWeek.index + 1} (${selWeek.startDay}-${selWeek.endDay} ${monthShortLabel(month, prefs)})",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "In: ${conv(result, prefs, selWeek.incomeUsd)} · Out: ${conv(result, prefs, selWeek.expensesUsd)}",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private fun barHeight(value: Double, max: Double): androidx.compose.ui.unit.Dp =
    ((value / max.coerceAtLeast(1.0)) * 128).coerceAtLeast(2.0).dp

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DistributionCard(result: AnalyticsCompactResult, prefs: FormatPreferences, isEmpty: Boolean, onOpenCategory: (String) -> Unit) {
    val colors = LocalAppColors.current
    val series = listOfNotNull(
        colors.accent, colors.chartSecondary, colors.success, colors.warning, colors.destructive, colors.accentStrong,
    ).distinct()
    val total = result.categories.sumOf { it.amountUsd }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardLabel("SPENDING DISTRIBUTION", modifier = Modifier.weight(1f))
            Text("${result.categories.size} categories", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isEmpty || result.categories.isEmpty()) {
            Text(
                "No spending recorded this month.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            return@SectionCard
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp).height(14.dp)
                .clip(RoundedCornerShape(7.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            result.categories.forEachIndexed { index, category ->
                val weight = if (total > 0) (category.amountUsd / total).toFloat() else 0f
                if (weight > 0f) {
                    Box(
                        Modifier.weight(weight).fillMaxHeight()
                            .background(series[index % series.size]),
                    )
                }
            }
        }
        result.categories.forEachIndexed { index, category ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
            val color = series[index % series.size]
            val pct = if (total > 0) Math.round(category.amountUsd / total * 100) else 0
            val maxAmount = result.categories.maxOfOrNull { it.amountUsd } ?: 1.0
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (category.categoryId != null) Modifier.clickable { onOpenCategory(category.categoryId) } else Modifier)
                    .padding(vertical = 11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initialsOf(category.name), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(category.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${category.count} transaction${if (category.count == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(conv(result, prefs, category.amountUsd), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        Text("$pct% of spend", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (category.categoryId != null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
                Box(
                    Modifier.fillMaxWidth().padding(top = 9.dp).height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier.fillMaxWidth(if (maxAmount > 0) (category.amountUsd / maxAmount).toFloat().coerceIn(0f, 1f) else 0f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color),
                    )
                }
            }
        }
    }
}

private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

@Composable
private fun ModulesCard(result: AnalyticsCompactResult, prefs: FormatPreferences, onNavigate: (String) -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column {
            CardLabel("ACROSS YOUR MONEY", modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
            ModuleRow(
                tile = "PF",
                name = "Personal finance",
                sub = "In ${conv(result, prefs, result.incomeUsd)} · Out ${conv(result, prefs, result.expensesUsd)} · Net ${conv(result, prefs, result.incomeUsd - result.expensesUsd)}",
                onClick = { onNavigate(Routes.TRANSACTIONS) },
            )
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ModuleRow(
                tile = "LG",
                name = "Ledger",
                sub = "Gave ${conv(result, prefs, result.ledgerGaveUsd)} · Got ${conv(result, prefs, result.ledgerGotUsd)} · Owed to you ${conv(result, prefs, result.owedUsd)} · You owe ${conv(result, prefs, result.oweUsd)}",
                onClick = { onNavigate(Routes.LEDGER) },
            )
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ModuleRow(
                tile = "GR",
                name = "Groups",
                sub = "Your share ${conv(result, prefs, result.groupShareUsd)} · Settlements net ${signedConv(result, prefs, result.groupSettlementsNetUsd)}",
                onClick = { onNavigate(Routes.GROUPS) },
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ModuleRow(tile: String, name: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(tile, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** Layout-shaped cold-start skeleton (controls stay real, content blocks shimmer). */
@Composable
private fun AnalyticsSkeleton() {
    val colors = LocalAppColors.current
    fun sk(modifier: Modifier = Modifier) = modifier.background(colors.shimmerBase).shimmer()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f)) {
                        Box(sk(Modifier.width(48.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                        Spacer(Modifier.height(8.dp))
                        Box(sk(Modifier.width(72.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
                        Spacer(Modifier.height(6.dp))
                        Box(sk(Modifier.width(56.dp).height(11.dp).clip(RoundedCornerShape(6.dp))))
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(16.dp))
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Column {
                Box(sk(Modifier.width(150.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                Spacer(Modifier.height(12.dp))
                Box(sk(Modifier.width(170.dp).height(20.dp).clip(RoundedCornerShape(8.dp))))
                Spacer(Modifier.height(16.dp))
                Box(sk(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp))))
            }
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Column {
                Box(sk(Modifier.width(180.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                Spacer(Modifier.height(12.dp))
                Box(sk(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))))
                Spacer(Modifier.height(14.dp))
                repeat(3) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(sk(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Box(sk(Modifier.width(110.dp).height(14.dp).clip(RoundedCornerShape(7.dp))))
                            Spacer(Modifier.height(6.dp))
                            Box(sk(Modifier.width(80.dp).height(11.dp).clip(RoundedCornerShape(6.dp))))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(16.dp))
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Column {
                Box(sk(Modifier.width(150.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                Spacer(Modifier.height(14.dp))
                repeat(3) {
                    Box(sk(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))))
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
