package com.ezfinance.app.ui.feature.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.repository.OverviewAccountItem
import com.ezfinance.app.data.repository.OverviewSnapshot
import com.ezfinance.app.ui.common.BankIcon
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EyeIcon
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatAmount
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.MonthPickerDialog
import com.ezfinance.app.ui.common.MonthRow
import com.ezfinance.app.ui.common.symbolMoney
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Documents every Overview card's destination; informational cards stay explicit. */
object OverviewCards {
    val navigableRoutes: List<String> = listOf(
        Routes.ACCOUNTS,
        Routes.TRANSACTIONS,
        Routes.GROUPS,
        Routes.BUDGET,
        Routes.GOALS,
        Routes.BILLS,
        Routes.LEDGER,
    )
    val informational: List<String> = listOf("Net savings", "Recent activity")
}

/** Symbol-first money for the Home big cards (₹ for INR); falls back to code prefix. */
fun overviewMoney(values: Map<String, Double>, prefs: FormatPreferences, hidden: Boolean = false): String =
    symbolMoney(values, prefs, hidden)

fun overviewMoneySingle(currency: String, amount: Double, prefs: FormatPreferences, hidden: Boolean = false): String =
    overviewMoney(mapOf(currency to amount), prefs, hidden)

private fun signedOverviewMoney(currency: String, amount: Double, prefs: FormatPreferences): String {
    val sign = if (amount < 0) "−" else "+"
    return sign + overviewMoneySingle(currency, kotlin.math.abs(amount), prefs)
}

private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

private fun monthYearLabel(month: YearMonth, prefs: FormatPreferences): String =
    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag(prefs.numberLocale)))

private fun monthShortLabel(month: YearMonth, prefs: FormatPreferences): String =
    month.format(DateTimeFormatter.ofPattern("MMM", Locale.forLanguageTag(prefs.numberLocale)))

@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    onNavigate: (String) -> Unit,
    onOpenTransactionsDir: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var showPicker by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    val isCurrentMonth = state.month == currentMonth

    val dotColor = when {
        state.refreshFailed -> colors.destructive
        state.isStale -> Color(0xFFE8A13A)
        else -> colors.success
    }

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp)) {
        when {
            state.isLoading && state.snapshot == null -> OverviewSkeleton()
            state.error != null && state.snapshot == null ->
                EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> Text("Nothing to show yet.", style = MaterialTheme.typography.bodyMedium)
            else -> {
                val snapshot = state.snapshot!!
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
                                TextButton(onClick = viewModel::refresh, enabled = !state.isRefreshing) {
                                    Text("Refresh")
                                }
                            }
                        }
                    }
                    item {
                        MonthRow(
                            month = state.month,
                            currentMonth = currentMonth,
                            onPrev = { viewModel.stepMonth(-1) },
                            onNext = { viewModel.stepMonth(1) },
                            onOpenPicker = { showPicker = true },
                            right = {
                                IconButton(onClick = viewModel::toggleEye) {
                                    Icon(
                                        if (state.eyeHidden) EyeOffIcon else EyeIcon,
                                        contentDescription = "Show or hide amounts",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            },
                        )
                    }
                    item {
                        BalanceCard(
                            snapshot = snapshot,
                            prefs = prefs,
                            hidden = state.eyeHidden,
                            dotColor = dotColor,
                            isCurrentMonth = isCurrentMonth,
                            periodShort = monthShortLabel(state.month, prefs),
                            onAccounts = { onNavigate(Routes.ACCOUNTS) },
                            onIncome = { onOpenTransactionsDir("in") },
                            onSpent = { onOpenTransactionsDir("out") },
                        )
                    }
                    item {
                        LedgerCard(
                            snapshot = snapshot,
                            prefs = prefs,
                            hidden = state.eyeHidden,
                            dotColor = dotColor,
                            onLedger = { onNavigate(Routes.LEDGER) },
                        )
                    }
                    item {
                        AccountsSection(
                            snapshot = snapshot,
                            prefs = prefs,
                            hidden = state.eyeHidden,
                            today = today,
                            onAccounts = { onNavigate(Routes.ACCOUNTS) },
                        )
                    }
                    if (isCurrentMonth && snapshot.dueBills.isNotEmpty()) {
                        item {
                            BillsStrip(
                                snapshot = snapshot,
                                prefs = prefs,
                                onBills = { onNavigate(Routes.BILLS) },
                            )
                        }
                    }
                    item { BudgetsCard(snapshot, prefs) { onNavigate(Routes.BUDGET) } }
                    item { GoalsCard(snapshot, prefs) { onNavigate(Routes.GOALS) } }
                    item { GroupsCard(snapshot, prefs) { onNavigate(Routes.GROUPS) } }
                    item { ContactsCard(snapshot, prefs) { onNavigate(Routes.LEDGER) } }
                    item { RecentCard(snapshot, prefs) { onNavigate(Routes.TRANSACTIONS) } }
                }
            }
        }
    }

    if (showPicker) {
        MonthPickerDialog(
            current = state.month,
            selectedDay = if (isCurrentMonth) today.dayOfMonth else 1,
            today = today,
            weekStart = prefs.weekStart,
            numberLocale = prefs.numberLocale,
            onPick = { picked, day ->
                showPicker = false
                viewModel.selectMonth(picked)
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun BigCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(18.dp),
    ) {
        Column(content = { content() })
    }
}

@Composable
private fun BigCardHead(label: String, dotColor: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            fontSize = 11.sp,
            letterSpacing = 0.12.em,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
    }
}

@Composable
private fun SubCard(
    label: String,
    amountText: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    fontSize = 11.sp,
                    letterSpacing = 0.1.em,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    amountText,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BalanceCard(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    dotColor: Color,
    isCurrentMonth: Boolean,
    periodShort: String,
    onAccounts: () -> Unit,
    onIncome: () -> Unit,
    onSpent: () -> Unit,
) {
    val colors = LocalAppColors.current
    val kpis = snapshot.kpis
    val singleCurrency = kpis.incomeByCurrency.keys.singleOrNull()
    val savingsRate = if (singleCurrency != null && kpis.expensesByCurrency.keys == setOf(singleCurrency)) {
        val inc = kpis.incomeByCurrency[singleCurrency] ?: 0.0
        val spent = kpis.expensesByCurrency[singleCurrency] ?: 0.0
        if (inc > 0) (inc - spent) / inc * 100 else null
    } else {
        null
    }
    BigCard {
        BigCardHead("TOTAL AVAILABLE BALANCE", dotColor)
        Spacer(Modifier.height(10.dp))
        Text(
            overviewMoney(kpis.balanceByCurrency, prefs, hidden),
            fontSize = 33.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight(650),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            modifier = Modifier.fillMaxWidth().clickable { onAccounts() },
        )
        if (savingsRate != null) {
            Row(Modifier.padding(top = 2.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(colors.success))
                Spacer(Modifier.width(7.dp))
                Text(
                    "Saved ${"%.1f".format(Locale.US, savingsRate)}% ${if (isCurrentMonth) "this month" else "in $periodShort"}",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.success,
                )
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubCard(
                label = "INCOME",
                amountText = overviewMoney(kpis.incomeByCurrency, prefs, hidden),
                icon = Icons.Filled.KeyboardArrowDown,
                tint = colors.success,
                modifier = Modifier.weight(1f),
                onClick = onIncome,
            )
            SubCard(
                label = "SPENT",
                amountText = overviewMoney(kpis.expensesByCurrency, prefs, hidden),
                icon = Icons.Filled.KeyboardArrowUp,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
                onClick = onSpent,
            )
        }
        if (savingsRate != null && singleCurrency != null) {
            val inc = kpis.incomeByCurrency[singleCurrency] ?: 0.0
            val spent = kpis.expensesByCurrency[singleCurrency] ?: 0.0
            val pacePct = if (inc > 0) Math.round(spent / inc * 100) else 0
            val today = LocalDate.now()
            val daysLeft = today.lengthOfMonth() - today.dayOfMonth
            Text(
                if (isCurrentMonth) "$pacePct% of this month's income spent · $daysLeft days left"
                else "$pacePct% of income spent · month closed",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun LedgerCard(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    dotColor: Color,
    onLedger: () -> Unit,
) {
    val colors = LocalAppColors.current
    val kpis = snapshot.kpis
    val netByCurrency = kpis.owedByCurrency.keys.union(kpis.oweByCurrency.keys)
        .associateWith { cur -> (kpis.owedByCurrency[cur] ?: 0.0) - (kpis.oweByCurrency[cur] ?: 0.0) }
    // Drop zero nets so an empty ledger renders the empty-map em dash.
    val netFiltered = netByCurrency.filterValues { kotlin.math.abs(it) >= 0.01 }
        .ifEmpty { emptyMap() }
    BigCard(onClick = onLedger) {
        BigCardHead("LEDGER BALANCE", dotColor)
        Spacer(Modifier.height(10.dp))
        Text(
            overviewMoney(netFiltered, prefs, hidden),
            fontSize = 33.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight(650),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubCard(
                label = "YOU ARE OWED",
                amountText = overviewMoney(kpis.owedByCurrency, prefs, hidden),
                icon = Icons.Filled.KeyboardArrowDown,
                tint = colors.success,
                modifier = Modifier.weight(1f),
            )
            SubCard(
                label = "YOU OWE",
                amountText = overviewMoney(kpis.oweByCurrency, prefs, hidden),
                icon = Icons.Filled.KeyboardArrowUp,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AccountsSection(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    today: LocalDate,
    onAccounts: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "ACCOUNTS",
            fontSize = 12.sp,
            letterSpacing = 0.1.em,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(snapshot.accounts.size.toString(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onAccounts) { Text("View all") }
    }
    if (snapshot.accounts.isEmpty()) {
        Text("No accounts yet.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
        return
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 12.dp),
    ) {
        items(snapshot.accounts, key = { it.id }) { account ->
            Box(
                Modifier
                    .width(230.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .clickable { onAccounts() }
                    .padding(16.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(BankIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (account.last4 != null) {
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            ) {
                                Text(account.last4, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    Text(
                        account.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                    Text("Available Balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (account.amount == null) {
                        Text("Active", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    } else {
                        Text(
                            overviewMoneySingle(account.currency, account.amount, prefs, hidden),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (account.asOfDate != null) {
                        Text(
                            "as of ${asOfLabel(account.asOfDate, today, prefs)}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 14.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun asOfLabel(dateIso: String, today: LocalDate, prefs: FormatPreferences): String {
    val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return dateIso
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> formatDateIso(dateIso, prefs)
    }
}

@Composable
private fun BillsStrip(snapshot: OverviewSnapshot, prefs: FormatPreferences, onBills: () -> Unit) {
    val bills = snapshot.dueBills
    if (bills.isEmpty()) return
    val totalByCurrency = bills.mapNotNull { bill ->
        val amt = bill.amount ?: return@mapNotNull null
        val cur = bill.currency ?: return@mapNotNull null
        cur to amt
    }.groupBy({ it.first }, { it.second }).mapValues { (_, amounts) -> amounts.sum() }
    val next = bills.first()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable { onBills() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${bills.size} bill${if (bills.size == 1) "" else "s"} due this week",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        if (totalByCurrency.isNotEmpty()) append("${overviewMoney(totalByCurrency, prefs)} total · ")
                        append("next ${next.name} · ${formatDateIso(next.dueDate, prefs)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ModuleCard(title: String, onViewAll: () -> Unit, headerExtra: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(8.dp))
                headerExtra()
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onViewAll) { Text("View all") }
            }
            content()
        }
    }
}

@Composable
private fun BudgetsCard(snapshot: OverviewSnapshot, prefs: FormatPreferences, onBudget: () -> Unit) {
    ModuleCard("Budgets", onBudget) {
        if (snapshot.budgets.isEmpty()) {
            Text("No active budgets yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            snapshot.budgets.forEach { item ->
                val spentText = item.spent?.let { overviewMoneySingle(item.currency, it, prefs) } ?: "—"
                val totalText = item.total?.let { overviewMoneySingle(item.currency, it, prefs) } ?: "—"
                Text(
                    "${item.name} · $spentText of $totalText spent",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LinearProgressIndicator(
                    progress = { (item.percent / 100.0).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun GoalsCard(snapshot: OverviewSnapshot, prefs: FormatPreferences, onGoals: () -> Unit) {
    ModuleCard("Goals", onGoals) {
        val goal = snapshot.goals.firstOrNull()
        if (goal == null) {
            Text("No active goals yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            val savedText = goal.spent?.let { overviewMoneySingle(goal.currency, it, prefs) } ?: "—"
            val totalText = goal.total?.let { overviewMoneySingle(goal.currency, it, prefs) } ?: "—"
            Text(
                "${goal.name} · $savedText saved of $totalText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LinearProgressIndicator(
                progress = { (goal.percent / 100.0).coerceIn(0.0, 1.0).toFloat() },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
            val left = if (goal.spent != null && goal.total != null) goal.total - goal.spent else null
            Text(
                buildString {
                    if (left != null) append("${overviewMoneySingle(goal.currency, left, prefs)} left")
                    if (!goal.deadline.isNullOrBlank()) {
                        if (left != null) append(" · ")
                        append("by ${monthYearLabel(YearMonth.from(LocalDate.parse(goal.deadline)), prefs)}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GroupsCard(snapshot: OverviewSnapshot, prefs: FormatPreferences, onGroups: () -> Unit) {
    val colors = LocalAppColors.current
    val totalByCurrency = snapshot.groupNets.groupBy({ it.currency }, { it.amount }).mapValues { (_, amounts) -> amounts.sum() }
    ModuleCard(
        title = "Groups",
        onViewAll = onGroups,
        headerExtra = {
            if (totalByCurrency.isNotEmpty()) {
                val single = totalByCurrency.entries.singleOrNull()
                Text(
                    if (single != null) {
                        val sign = if (single.value < 0) "−" else "+"
                        sign + overviewMoneySingle(single.key, kotlin.math.abs(single.value), prefs) + " net"
                    } else {
                        overviewMoney(totalByCurrency, prefs) + " net"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (single != null && single.value < 0) MaterialTheme.colorScheme.error else colors.success,
                )
            }
        },
    ) {
        if (snapshot.groupNets.isEmpty()) {
            Text("No group balances yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            snapshot.groupNets.sortedByDescending { kotlin.math.abs(it.amount) }.take(3).forEach { net ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(net.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        signedOverviewMoney(net.currency, net.amount, prefs),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (net.amount >= 0) colors.success else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsCard(snapshot: OverviewSnapshot, prefs: FormatPreferences, onLedger: () -> Unit) {
    val colors = LocalAppColors.current
    ModuleCard("Ledger", onLedger) {
        if (snapshot.contacts.isEmpty()) {
            Text("No ledger contacts yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            snapshot.contacts.sortedByDescending { kotlin.math.abs(it.balance) }.take(3).forEach { contact ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initialsOf(contact.name), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(contact.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (contact.balance >= 0) "Owes you" else "You owe", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        signedOverviewMoney(contact.currency, contact.balance, prefs),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (contact.balance >= 0) colors.success else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentCard(snapshot: OverviewSnapshot, prefs: FormatPreferences, onTransactions: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Recent transactions", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        TextButton(onClick = onTransactions) { Text("View all") }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column {
            if (snapshot.recent.isEmpty()) {
                Text("No transactions yet.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
            } else {
                snapshot.recent.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(initialsOf(item.description), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.description, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.category ?: "—"} · ${formatDateIso(item.date, prefs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            signedOverviewMoney(item.currency, if (item.direction == "in") item.amount else -item.amount, prefs),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.direction == "in") LocalAppColors.current.success else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

/** Layout-shaped cold-start skeleton matching the redesigned Overview geometry. */
@Composable
private fun OverviewSkeleton() {
    val colors = LocalAppColors.current
    fun sk(modifier: Modifier = Modifier) = modifier.background(colors.shimmerBase).shimmer()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(sk(Modifier.width(232.dp).height(46.dp).clip(Capsule())))
            Spacer(Modifier.weight(1f))
            Box(sk(Modifier.size(42.dp).clip(CircleShape)))
        }
        // Balance + ledger big cards
        repeat(2) { cardIndex ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(colors.shimmerBase).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .padding(18.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(sk(Modifier.width(150.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                        Spacer(Modifier.weight(1f))
                        Box(sk(Modifier.size(9.dp).clip(CircleShape)))
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(sk(Modifier.width(180.dp).height(26.dp).clip(RoundedCornerShape(8.dp))))
                    Spacer(Modifier.height(10.dp))
                    Box(sk(Modifier.width(130.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(sk(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp))))
                        Box(sk(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp))))
                    }
                    if (cardIndex == 0) {
                        Spacer(Modifier.height(12.dp))
                        Box(sk(Modifier.width(200.dp).height(12.dp).clip(RoundedCornerShape(6.dp))).align(Alignment.CenterHorizontally))
                    }
                }
            }
        }
        // Accounts header + carousel
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(sk(Modifier.width(110.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
            Spacer(Modifier.weight(1f))
            Box(sk(Modifier.width(52.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(2) {
                Box(
                    Modifier.width(230.dp).height(168.dp).clip(RoundedCornerShape(20.dp))
                        .background(colors.shimmerBase).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                ) {
                    Column {
                        Box(sk(Modifier.size(40.dp).clip(CircleShape)))
                        Spacer(Modifier.height(18.dp))
                        Box(sk(Modifier.width(140.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
                        Spacer(Modifier.height(10.dp))
                        Box(sk(Modifier.width(90.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                        Spacer(Modifier.height(8.dp))
                        Box(sk(Modifier.width(110.dp).height(20.dp).clip(RoundedCornerShape(8.dp))))
                    }
                }
            }
        }
        // Bills strip
        Box(sk(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp))))
        // Module cards
        repeat(4) { cardIndex ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(colors.shimmerBase).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Column {
                    Box(sk(Modifier.width(110.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
                    Spacer(Modifier.height(14.dp))
                    repeat(if (cardIndex == 3) 3 else 2) {
                        Box(sk(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))))
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        // Recent transactions title + rows
        Box(sk(Modifier.width(150.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
        repeat(5) {
            Box(sk(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))))
        }
    }
}
