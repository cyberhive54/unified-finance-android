package com.ezfinance.app.ui.feature.budget

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.groupBudgets
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.theme.LocalAppColors
import java.util.Locale

private fun money(values: Map<String, Double>): String = if (values.isEmpty()) {
    "—"
} else {
    values.entries.sortedBy { it.key }.joinToString(" · ") { (currency, amount) -> money(currency, amount) }
}

private fun money(currency: String, amount: Double): String =
    String.format(Locale.US, "%s %,.2f", currency, amount)

private fun BudgetDrawer.targetId(): String? = when (this) {
    is BudgetDrawer.Edit -> id
    is BudgetDrawer.View -> id
    is BudgetDrawer.History -> id
    is BudgetDrawer.Rollover -> id
    else -> null
}

private fun periodLabel(period: String): String = when (period) {
    "weekly" -> "Weekly"
    "monthly" -> "Monthly"
    "yearly" -> "Yearly"
    else -> "Custom range"
}

@Composable
private fun KpiBand(kpis: BudgetKpis) {
    EZCard {
        Text("This period", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Budgeted", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(kpis.budgeted), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("Spent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(kpis.spent), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Remaining", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(kpis.remaining), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("Over budget", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    kpis.overCount.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (kpis.overCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun BudgetRow(item: BudgetItem, onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        EZCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.budget.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (item.budget.recurring) {
                    Text(
                        "Recurring",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "${periodLabel(item.budget.period)} · ${
                    String.format(
                        Locale.US,
                        "%s %,.2f of %s %,.2f",
                        item.budget.currency, item.spent, item.budget.currency, item.budget.amount,
                    )
                }",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { (item.percent / 100.0).coerceIn(0.0, 1.0).toFloat() },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                color = if (item.spent > item.budget.amount) MaterialTheme.colorScheme.error else LocalAppColors.current.accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            val detail = if (item.spent > item.budget.amount) {
                "${item.percent.toInt()}% used · over budget"
            } else {
                "${item.percent.toInt()}% used · ${money(item.budget.currency, item.remaining)} left"
            }
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun BudgetFormDrawer(state: BudgetUiState, viewModel: BudgetViewModel) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(
            if (state.drawer is BudgetDrawer.Edit) "Edit budget" else "New budget",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Name", state.name, viewModel::onName, error = state.formError)
        EZField("Amount", state.amount, viewModel::onAmount, error = state.formError)
        EZField("Currency", state.currency, viewModel::onCurrency)
        Text("Period", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("weekly", "monthly", "yearly", "custom").forEach { value ->
                FilterChip(
                    selected = state.period == value,
                    onClick = { viewModel.onPeriod(value) },
                    label = { Text(periodLabel(value)) },
                )
            }
        }
        if (state.period == "custom") {
            EZField("Start date (YYYY-MM-DD)", state.startDate, viewModel::onStartDate)
            EZField("End date (YYYY-MM-DD)", state.endDate, viewModel::onEndDate)
        }
        EZField("Category ID (optional)", state.categoryId, viewModel::onCategoryId)
        EZField("Parent budget ID (optional)", state.parentId, viewModel::onParentId)
        EZField("Notes (optional)", state.notes, viewModel::onNotes)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Rollover", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = state.rolloverEnabled, onCheckedChange = viewModel::onRolloverEnabled)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Recurring (label only)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = state.recurring, onCheckedChange = viewModel::onRecurring)
        }
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(if (state.isSaving) "Saving…" else "Save budget", viewModel::save, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun BudgetDetailDrawer(
    item: BudgetItem,
    logs: List<BudgetLogRow>,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(item.budget.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(periodLabel(item.budget.period), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (item.budget.recurring) {
            Text("Recurring", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text("Budgeted ${money(item.budget.currency, item.budget.amount)}", style = MaterialTheme.typography.bodyMedium)
        Text("Spent ${money(item.budget.currency, item.spent)}", style = MaterialTheme.typography.bodyMedium)
        Text("Remaining ${money(item.budget.currency, item.remaining)}", style = MaterialTheme.typography.bodyMedium)
        if (item.budget.notes != null) {
            Text(item.budget.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text("${logs.size} log entries", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { viewModel.openHistory(item.budget.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("View history")
        }
        TextButton(onClick = { viewModel.openEdit(item) }, modifier = Modifier.fillMaxWidth()) { Text("Edit") }
        TextButton(onClick = { viewModel.openRollover(item.budget.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("Roll over to next period")
        }
        Text(
            "Removing keeps the log history and stops this budget from appearing in active lists.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = { viewModel.remove(item.budget.id) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSaving,
        ) { Text("Remove budget") }
    }
}

@Composable
private fun BudgetHistoryDrawer(item: BudgetItem, logs: List<BudgetLogRow>, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("History · ${item.budget.name}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        if (logs.isEmpty()) {
            Text("No history yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            logs.forEach { log ->
                EZCard {
                    Text(log.action.replace("_", " "), style = MaterialTheme.typography.titleSmall)
                    log.amount?.let { Text(money(item.budget.currency, it), style = MaterialTheme.typography.labelMedium) }
                    if (log.createdAt.isNotBlank()) {
                        Text(log.createdAt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
    }
}

@Composable
private fun BudgetRolloverDrawer(
    item: BudgetItem,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Roll over ${item.budget.name}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Spent ${money(item.budget.currency, item.spent)} of ${money(item.budget.currency, item.budget.amount)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Rollover amount", state.rolloverAmount, viewModel::onRolloverAmount)
        val preview = state.rolloverPreview
        if (preview != null) {
            EZCard {
                Text("Preview", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Next amount ${money(item.budget.currency, preview.amount)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${preview.range.start} → ${preview.range.end}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                "Enter a number to preview the next budget. Nothing is written until you apply it.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(
            if (state.isSaving) "Applying…" else "Apply rollover",
            { viewModel.applyRollover(item.budget.id) },
            enabled = !state.isSaving && preview != null,
        )
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun BudgetLists(
    state: BudgetUiState,
    snapshot: BudgetSnapshot,
    viewModel: BudgetViewModel,
    modifier: Modifier = Modifier,
) {
    val items = itemsForTab(snapshot, state.tab)
    if (items.isEmpty()) {
        Text(
            if (state.tab == BudgetTab.HISTORY.key) {
                "No finished budgets yet. Rolled-over and inactive budgets appear here."
            } else {
                "No active budgets yet. Create one to track spending against a plan."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EZButton("Create a budget", viewModel::openCreate)
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.tab == BudgetTab.ACTIVE.key) {
            groupBudgets(items).forEach { group ->
                item {
                    Text(
                        group.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(group.items, key = { it.budget.id }) { entry ->
                    BudgetRow(entry) { viewModel.openView(entry.budget.id) }
                }
            }
        } else {
            items(items, key = { it.budget.id }) { entry ->
                BudgetRow(entry) { viewModel.openView(entry.budget.id) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION") // rememberModalBottomSheetState migration tracked for a later slice.
@Composable
private fun BudgetDrawerSheet(state: BudgetUiState, snapshot: BudgetSnapshot, viewModel: BudgetViewModel) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val drawer = state.drawer
        val selected = drawer.targetId()?.let { id ->
            snapshot.active.firstOrNull { it.budget.id == id }
                ?: snapshot.history.firstOrNull { it.budget.id == id }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (drawer) {
                BudgetDrawer.None -> Unit
                BudgetDrawer.Create -> BudgetFormDrawer(state, viewModel)
                is BudgetDrawer.Edit -> if (selected != null) BudgetFormDrawer(state, viewModel)
                is BudgetDrawer.View -> if (selected != null) {
                    BudgetDetailDrawer(
                        selected,
                        snapshot.logs.filter { it.budgetId == selected.budget.id },
                        state,
                        viewModel,
                    )
                }
                is BudgetDrawer.History -> if (selected != null) {
                    BudgetHistoryDrawer(
                        selected,
                        snapshot.logs.filter { it.budgetId == selected.budget.id },
                        viewModel::closeDrawer,
                    )
                }
                is BudgetDrawer.Rollover -> if (selected != null) BudgetRolloverDrawer(selected, state, viewModel)
            }
        }
    }
}

@Composable
fun BudgetScreen(viewModel: BudgetViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Budget",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::openCreate) { Text("New budget") }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("Your budgets could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                val snapshot = state.snapshot!!
                KpiBand(budgetKpis(snapshot))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BudgetTab.entries.forEach { tab ->
                        FilterChip(
                            selected = state.tab == tab.key,
                            onClick = { viewModel.selectTab(tab.key) },
                            label = {
                                Text(
                                    when (tab) {
                                        BudgetTab.ACTIVE -> "Active"
                                        BudgetTab.HISTORY -> "History"
                                    },
                                )
                            },
                        )
                    }
                }
                BudgetLists(state, snapshot, viewModel, Modifier.fillMaxSize().weight(1f))
            }
        }
    }

    if (state.drawer != BudgetDrawer.None && state.snapshot != null) {
        BudgetDrawerSheet(state, state.snapshot!!, viewModel)
    }
}
