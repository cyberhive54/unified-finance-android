package com.ezfinance.app.ui.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import java.util.Locale

@Composable
private fun signedMoney(item: TransactionItem): String {
    val sign = if (item.direction == "in") "+" else "-"
    return sign + com.ezfinance.app.ui.common.money(
        item.currency,
        item.amount,
        com.ezfinance.app.ui.common.LocalFormatPreferences.current,
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TransactionRow(item: TransactionItem, onQuickActions: () -> Unit) {
  Box(
    Modifier.combinedClickable(
        onClick = {},
        onLongClick = onQuickActions,
        onLongClickLabel = "More actions",
    ),
  ) {
    EZCard {
        Text(item.description, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(com.ezfinance.app.ui.common.formatDateIso(item.date, com.ezfinance.app.ui.common.LocalFormatPreferences.current), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    IconButton(
        onClick = onQuickActions,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .size(48.dp),
    ) {
        Icon(
            androidx.compose.material.icons.Icons.Filled.MoreVert,
            contentDescription = "Transaction actions",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
  }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun FilterBar(state: TransactionsUiState, viewModel: TransactionsViewModel) {
    EZField("Search", state.query, viewModel::onQueryChange)
    EZSegmentedSelector(
        options = listOf("all", "in", "out"),
        selected = state.direction,
        onSelect = viewModel::onDirectionFilter,
        label = { value ->
            when (value) {
                "all" -> "All"
                "in" -> "Income"
                else -> "Expense"
            }
        },
    )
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
private fun AddTransactionForm(
    state: TransactionsUiState,
    viewModel: TransactionsViewModel,
    voiceParse: VoiceParse? = null,
    onSpeakAgain: () -> Unit = {},
    onCreateSplit: (VoiceParse) -> Unit = {},
) {
    EZCard {
        Text(if (state.editingId != null) "Edit transaction" else "New transaction", style = MaterialTheme.typography.titleMedium)
        if (voiceParse != null) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "From voice",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (voiceParse.needsGroupPick) {
                    TextButton(onClick = { onCreateSplit(voiceParse) }) { Text("Create split instead") }
                }
                TextButton(onClick = onSpeakAgain) { Text("Speak again") }
            }
        }
        EZField("Description", state.description, viewModel::onDescriptionChange)
        EZField("Amount", state.amount, viewModel::onAmountChange)
        EZSegmentedSelector(
            options = listOf("out", "in"),
            selected = state.newDirection,
            onSelect = viewModel::onNewDirectionChange,
            label = { value -> if (value == "in") "Income" else "Expense" },
        )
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    modifier: Modifier = Modifier,
    voicePrefill: VoiceParse? = null,
    onVoiceConsumed: () -> Unit = {},
    initialDirection: String? = null,
    onDirectionConsumed: () -> Unit = {},
    initialCategory: String? = null,
    onCategoryConsumed: () -> Unit = {},
    initialEditId: String? = null,
    onEditConsumed: () -> Unit = {},
    onSpeakAgain: () -> Unit = {},
    onCreateSplit: (VoiceParse) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    var voiceForBanner by remember { androidx.compose.runtime.mutableStateOf<VoiceParse?>(null) }
    var quickActionItem by remember { androidx.compose.runtime.mutableStateOf<TransactionItem?>(null) }
    var confirmDelete by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(voicePrefill) {
        if (voicePrefill != null) {
            voiceForBanner = voicePrefill
            viewModel.openPrefilled(
                description = voicePrefill.merchant ?: voicePrefill.contactName ?: voicePrefill.note ?: "",
                amount = voicePrefill.amount,
                direction = voicePrefill.direction,
                date = voicePrefill.date.orEmpty(),
                categoryHint = voicePrefill.categoryHint,
            )
            onVoiceConsumed()
        }
    }
    LaunchedEffect(initialDirection) {
        if (initialDirection != null) {
            viewModel.onDirectionFilter(initialDirection)
            onDirectionConsumed()
        }
    }
    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            viewModel.onCategoryFilter(initialCategory)
            onCategoryConsumed()
        }
    }
    LaunchedEffect(initialEditId, state.allItems) {
        val editId = initialEditId ?: return@LaunchedEffect
        val item = state.allItems.firstOrNull { it.id == editId } ?: return@LaunchedEffect
        viewModel.openEdit(item)
        onEditConsumed()
    }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState, fabLabel = "Add transaction", fabAction = { viewModel.openAdd() })

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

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
                    LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                        items(state.visibleItems, key = { it.id }) { item -> TransactionRow(item) { quickActionItem = item; confirmDelete = false } }
                    }
                }
            }
        }

    }
    if (quickActionItem != null) {
        val item = quickActionItem!!
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { quickActionItem = null; confirmDelete = false },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    item.description,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!confirmDelete) {
                    EZButton(
                        "Duplicate",
                        onClick = {
                            viewModel.openPrefilled(
                                description = item.description,
                                amount = item.amount,
                                direction = item.direction,
                                date = item.date,
                                accountIdHint = item.accountId,
                                categoryHint = null,
                            )
                            quickActionItem = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EZButton(
                        "Edit",
                        onClick = {
                            viewModel.openEdit(item)
                            quickActionItem = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Delete") }
                } else {
                    Text(
                        "Delete this transaction? It is soft-deleted and recorded in activity history.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EZButton(
                        "Delete transaction",
                        onClick = {
                            viewModel.softDelete(item.id)
                            confirmDelete = false
                            quickActionItem = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { confirmDelete = false },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Keep it") }
                }
                Spacer(Modifier.height(4.dp))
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
                AddTransactionForm(state, viewModel, voiceForBanner, onSpeakAgain, onCreateSplit)
            }
        }
    }
}

