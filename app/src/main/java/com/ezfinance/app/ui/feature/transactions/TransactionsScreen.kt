package com.ezfinance.app.ui.feature.transactions

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import java.util.Locale

private fun signedMoney(item: TransactionItem): String {
    val sign = if (item.direction == "in") "+" else "-"
    return String.format(Locale.US, "%s%s %,.2f", sign, item.currency, item.amount)
}

@Composable
private fun TransactionRow(item: TransactionItem) {
    EZCard {
        Text(item.description, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(item.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (item.hasAttachment) {
            Text("attachment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            signedMoney(item),
            style = MaterialTheme.typography.titleLarge,
            color = if (item.direction == "in") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun FilterBar(state: TransactionsUiState, viewModel: TransactionsViewModel) {
    EZField("Search", state.query, viewModel::onQueryChange)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("all", "in", "out").forEach { value ->
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), 
                selected = state.direction == value,
                onClick = { viewModel.onDirectionFilter(value) },
                label = {
                    Text(
                        when (value) {
                            "all" -> "All"
                            "in" -> "Income"
                            else -> "Expense"
                        },
                    )
                },
            )
        }
    }
    TextButton(onClick = viewModel::toggleFilters) {
        Text(if (state.showFilters) "Hide filters" else "More filters")
    }
    if (state.showFilters) {
        EZField("Account ID", state.accountFilter, viewModel::onAccountFilter)
        EZField("Category ID", state.categoryFilter, viewModel::onCategoryFilter)
        EZField("From date (YYYY-MM-DD)", state.fromDate, viewModel::onFromDate)
        EZField("To date (YYYY-MM-DD)", state.toDate, viewModel::onToDate)
    }
}

@Composable
private fun AddTransactionForm(state: TransactionsUiState, viewModel: TransactionsViewModel) {
    EZCard {
        Text("New transaction", style = MaterialTheme.typography.titleMedium)
        EZField("Description", state.description, viewModel::onDescriptionChange)
        EZField("Amount", state.amount, viewModel::onAmountChange)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), 
                selected = state.newDirection == "out",
                onClick = { viewModel.onNewDirectionChange("out") },
                label = { Text("Expense") },
            )
            FilterChip(modifier = Modifier.heightIn(min = 48.dp), 
                selected = state.newDirection == "in",
                onClick = { viewModel.onNewDirectionChange("in") },
                label = { Text("Income") },
            )
        }
        EZField("Date (YYYY-MM-DD)", state.date, viewModel::onDateChange)
        EZField("Account ID", state.accountId, viewModel::onAccountChange)
        EZField("Category ID (optional)", state.categoryId, viewModel::onCategoryChange)
        state.formError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
        }
        EZButton("Save transaction", viewModel::create, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeAdd, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun TransactionsScreen(viewModel: TransactionsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("Transactions", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::openAdd) { Text("Add") }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.allItems.isEmpty() -> {
                Text("No transactions yet.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Add your first transaction", viewModel::openAdd)
            }
            else -> {
                FilterBar(state, viewModel)
                if (state.visibleItems.isEmpty()) {
                    Text("No transactions match these filters.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(Modifier.fillMaxSize().weight(1f)) {
                        items(state.visibleItems, key = { it.id }) { item -> TransactionRow(item) }
                    }
                }
            }
        }

    }
    if (state.showAdd) {
        @OptIn(ExperimentalMaterial3Api::class)
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = viewModel::closeAdd,
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth().padding(16.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                AddTransactionForm(state, viewModel)
            }
        }
    }
}

