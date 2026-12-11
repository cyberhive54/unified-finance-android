package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.domain.SimplifiedDebt
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import java.util.Locale

@Composable
private fun nets(values: Map<String, Double>): String =
    if (values.isEmpty()) "Settled up" else com.ezfinance.app.ui.common.money(values, com.ezfinance.app.ui.common.LocalFormatPreferences.current)

private fun nameOf(state: GroupsUiState, id: String): String = state.memberNames[id] ?: "Member ${id.take(8)}"

@Composable
private fun GroupCard(group: GroupSummary, selected: Boolean, onClick: () -> Unit) {
    EZCard(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Text(
            group.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            group.currency,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            nets(group.myNetByCurrency),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (selected) Text("Selected", style = MaterialTheme.typography.labelSmall)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SettleUp(suggestions: List<SimplifiedDebt>, memberNames: Map<String, String>) {
    EZCard {
        Text("Settle up", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (suggestions.isEmpty()) {
            Text("Nothing to settle.", style = MaterialTheme.typography.bodyMedium)
        } else {
            suggestions.forEach { debt ->
                Text(
                    "${memberNames[debt.fromUserId] ?: "Member ${debt.fromUserId.take(8)}"} → " +
                        "${memberNames[debt.toUserId] ?: "Member ${debt.toUserId.take(8)}"}: " +
                        com.ezfinance.app.ui.common.money(debt.currency, debt.amount, com.ezfinance.app.ui.common.LocalFormatPreferences.current),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
fun GroupsScreen(
    viewModel: GroupsViewModel,
    modifier: Modifier = Modifier,
    onOpenGroup: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Group nets and settle-up suggestions. Invite/join is deferred to a later slice.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when {
            state.isLoading -> EZSkeleton(rows = 3)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.groups.isEmpty() -> Text("No groups yet.", style = MaterialTheme.typography.bodyMedium)
            else -> {
                state.selected?.let { group ->
                    Text("${group.name} · balances", style = MaterialTheme.typography.titleMedium)
                    group.memberNets.forEach { net ->
                        Text(
                            "${nameOf(state, net.memberId)} · ${net.currency} ${com.ezfinance.app.ui.common.formatAmount(net.amount, com.ezfinance.app.ui.common.LocalFormatPreferences.current)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SettleUp(group.suggestions, state.memberNames)
                }
                LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                    items(state.groups, key = { it.id }) { group ->
                        GroupCard(group, group.id == state.selectedId) {
                            viewModel.select(group.id)
                            onOpenGroup(group.id)
                        }
                    }
                }
            }
        }
    }
}
