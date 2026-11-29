package com.ezfinance.app.ui.feature.ledger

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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.ezfinance.app.data.repository.LedgerItem
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.money

private fun moneyInline(currency: String, amount: Double): String = money(currency, amount)

@Composable
private fun KpiBand(state: LedgerUiState) {
    val kpis = state.snapshot?.kpis
    EZCard {
        Text("Ledger summary", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("You are owed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(kpiText(kpis?.owed ?: emptyMap()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("You owe", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(kpiText(kpis?.owe ?: emptyMap()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun FilterBar(state: LedgerUiState, viewModel: LedgerViewModel) {
    EZField("Search", state.query, viewModel::onQuery)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("all" to "All", "in" to "You Gave", "out" to "You Got").forEach { (value, label) ->
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), selected = state.type == value, onClick = { viewModel.onType(value) }, label = { Text(label) })
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DatePreset.entries.forEach { preset ->
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), 
                selected = state.preset == preset,
                onClick = { viewModel.onPreset(preset) },
                label = {
                    Text(
                        when (preset) {
                            DatePreset.ALL -> "All"
                            DatePreset.THIS_MONTH -> "This month"
                            DatePreset.LAST_30_DAYS -> "30 days"
                            DatePreset.LAST_90_DAYS -> "90 days"
                            DatePreset.CUSTOM -> "Custom"
                        },
                    )
                },
            )
        }
    }
    if (state.preset == DatePreset.CUSTOM) {
        EZField("From (YYYY-MM-DD)", state.customFrom, viewModel::onCustomFrom)
        EZField("To (YYYY-MM-DD)", state.customTo, viewModel::onCustomTo)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("recent" to "Recent", "highest" to "Highest", "least" to "Least").forEach { (value, label) ->
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), selected = state.sort == value, onClick = { viewModel.onSort(value) }, label = { Text(label) })
        }
    }
    if (state.selected.isNotEmpty()) {
        EZButton("Delete selected (${state.selected.size})", viewModel::openBulkDelete)
    }
}

@Composable
private fun LedgerRow(item: LedgerItem, selected: Boolean, onToggle: () -> Unit, onEdit: () -> Unit) {
    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f)) {
                Text(item.contactName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(item.row.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.hasBill) {
                Text("Bill", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "${if (item.row.direction == "in") "You Gave" else "You Got"} · ${moneyInline(item.row.currency, item.row.amount)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "Running balance ${moneyInline(item.row.currency, item.running)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun EntryDrawer(state: LedgerUiState, viewModel: LedgerViewModel) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(
            if ((state.drawer as? LedgerDrawer.Entry)?.id == null) "New ledger entry" else "Edit ledger entry",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), selected = state.direction == "in", onClick = { viewModel.onDirection("in") }, label = { Text("You Gave") })
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), selected = state.direction == "out", onClick = { viewModel.onDirection("out") }, label = { Text("You Got") })
        }
        EZField("Amount", state.amount, viewModel::onAmount)
        EZField("Contact ID (optional)", state.contactId, viewModel::onFormContact)
        EZField("Date (YYYY-MM-DD)", state.date, viewModel::onDate)
        EZField("Description", state.description, viewModel::onDescription)
        EZField("Notes (optional)", state.notes, viewModel::onNotes)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(if (state.isSaving) "Saving…" else "Save entry", viewModel::save, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun BulkDeleteDrawer(state: LedgerUiState, viewModel: LedgerViewModel) {
    val count = (state.drawer as? LedgerDrawer.BulkDelete)?.ids?.size ?: 0
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Delete $count entries?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Entries are soft-deleted and a single audit row records the ids and reason. Nothing is removed from the database.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Reason (optional)", state.reason, viewModel::onReason)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(if (state.isSaving) "Deleting…" else "Soft delete", viewModel::deleteSelected, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun LedgerDrawerSheet(state: LedgerUiState, viewModel: LedgerViewModel) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (state.drawer) {
                is LedgerDrawer.Entry -> EntryDrawer(state, viewModel)
                is LedgerDrawer.BulkDelete -> BulkDeleteDrawer(state, viewModel)
                LedgerDrawer.None -> Unit
            }
        }
    }
}

@Composable
fun LedgerScreen(viewModel: LedgerViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    val visible = visibleItems(state.snapshot, state, state.today)
    val page = pageOf(visible, state.page, state.pageSize)

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Ledger",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { viewModel.quickAdd("in") }) { Text("You Gave") }
            TextButton(onClick = { viewModel.quickAdd("out") }) { Text("You Got") }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("The ledger could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                KpiBand(state)
                FilterBar(state, viewModel)
                if (visible.isEmpty()) {
                    Text("No ledger entries match these filters.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(Modifier.fillMaxSize().weight(1f)) {
                        items(page, key = { it.row.id }) { item ->
                            LedgerRow(
                                item = item,
                                selected = item.row.id in state.selected,
                                onToggle = { viewModel.toggle(item.row.id) },
                                onEdit = { viewModel.openEntry(item) },
                            )
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = viewModel::previousPage, enabled = state.page > 0) { Text("Previous") }
                                Text("Page ${state.page + 1}", style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = viewModel::nextPage, enabled = (state.page + 1) * state.pageSize < visible.size) {
                                    Text("Next")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.drawer != LedgerDrawer.None) LedgerDrawerSheet(state, viewModel)
}

