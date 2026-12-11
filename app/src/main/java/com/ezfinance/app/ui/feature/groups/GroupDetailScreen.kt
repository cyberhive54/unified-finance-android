package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GroupDetailTab(val label: String) {
    EXPENSES("Expenses"),
    BALANCES("Balances"),
    SETTLE("Settle"),
    ACTIVITY("Activity"),
    ANALYTICS("Analytics"),
}

/** Per-currency expense totals for the Analytics tab — display sums only, never balance logic. */
fun expenseTotalsByCurrency(summary: GroupSummary): Map<String, Double> =
    summary.expenses.groupingBy { it.currency }.fold(0.0) { acc, row -> acc + row.amount }

data class GroupDetailUiState(
    val summary: GroupSummary? = null,
    val activity: List<ActivityRow> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

class GroupDetailViewModel(
    private val groupsRepository: GroupsRepository,
    private val activityRepository: ActivityRepository,
    private val contactsRepository: ContactsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GroupDetailUiState())
    val uiState: StateFlow<GroupDetailUiState> = _uiState.asStateFlow()

    fun load(groupId: String) {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val summary = groupsRepository.load().getOrNull()?.firstOrNull { it.id == groupId }
            if (summary == null) {
                _uiState.update {
                    it.copy(isLoading = false, error = "Group not found or no longer available")
                }
                return@launch
            }
            val activity = activityRepository.loadActivity(groupId).getOrNull()?.rows.orEmpty()
            val names = runCatching {
                contactsRepository.load().getOrThrow().contacts.associate { it.contact.id to it.contact.name }
            }.getOrDefault(emptyMap())
            _uiState.update {
                it.copy(summary = summary, activity = activity, memberNames = names, isLoading = false)
            }
        }
    }
}

/** Group detail with selector-pill tabs (plan §1.5): Expenses · Balances · Settle · Activity · Analytics. */
@Composable
fun GroupDetailScreen(
    groupId: String,
    viewModel: GroupDetailViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(groupId) { viewModel.load(groupId) }
    var tab by remember { mutableStateOf(GroupDetailTab.EXPENSES) }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectorTrack(
            options = GroupDetailTab.entries,
            selected = tab,
            onSelect = { tab = it },
            label = { it.label },
        )
        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = { viewModel.load(groupId) })
            state.summary == null -> Text(
                "Group not found.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                val summary = state.summary!!
                LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                    when (tab) {
                        GroupDetailTab.EXPENSES -> {
                            if (summary.expenses.isEmpty()) {
                                item { EmptyLine("No expenses in this group yet.") }
                            } else {
                                items(summary.expenses, key = { it.id }) { expense ->
                                    EZCard {
                                        Text(
                                            expense.title.ifBlank { "Expense" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            "${money(expense.currency, expense.amount)} · ${expense.date} · ${expense.splitRule}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        GroupDetailTab.BALANCES -> {
                            if (summary.memberNets.isEmpty()) {
                                item { EmptyLine("All settled up. No outstanding balances.") }
                            } else {
                                items(summary.memberNets, key = { it.memberId + it.currency }) { net ->
                                    val name = state.memberNames[net.memberId] ?: net.memberId.take(8)
                                    EZCard {
                                        Text(
                                            "$name · ${money(net.currency, net.amount)}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (net.amount >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                        GroupDetailTab.SETTLE -> {
                            if (summary.suggestions.isEmpty()) {
                                item { EmptyLine("Nothing to settle right now.") }
                            } else {
                                items(summary.suggestions, key = { it.fromUserId + it.toUserId + it.currency }) { debt ->
                                    val from = state.memberNames[debt.fromUserId] ?: debt.fromUserId.take(8)
                                    val to = state.memberNames[debt.toUserId] ?: debt.toUserId.take(8)
                                    EZCard {
                                        Text(
                                            "$from pays $to ${money(debt.currency, debt.amount)}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                item {
                                    Text(
                                        "Suggestions only — recording a payment is not part of this screen yet.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        GroupDetailTab.ACTIVITY -> {
                            if (state.activity.isEmpty()) {
                                item { EmptyLine("No activity in this group yet.") }
                            } else {
                                items(state.activity, key = { it.id }) { row ->
                                    EZCard {
                                        Text(row.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${row.kind.replace('_', ' ')} · ${row.createdAt.take(16).replace('T', ' ')}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        GroupDetailTab.ANALYTICS -> {
                            val totals = expenseTotalsByCurrency(summary)
                            if (totals.isEmpty()) {
                                item { EmptyLine("No expenses to chart yet.") }
                            } else {
                                items(totals.entries.sortedBy { it.key }, key = { it.key }) { (currency, total) ->
                                    EZCard {
                                        Text(
                                            "$currency total · ${money(currency, total)}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            "${summary.expenses.count { it.currency == currency }} expenses",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}
