package com.ezfinance.app.ui.feature.overview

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.OverviewSnapshot
import com.ezfinance.app.data.repository.ProgressItem
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import java.util.Locale

/** Documents every Overview card's destination; informational cards stay explicit. */
object OverviewCards {
    val navigableRoutes: List<String> = listOf(
        com.ezfinance.app.ui.navigation.Routes.ACCOUNTS,
        com.ezfinance.app.ui.navigation.Routes.TRANSACTIONS,
        com.ezfinance.app.ui.navigation.Routes.GROUPS,
        com.ezfinance.app.ui.navigation.Routes.BUDGET,
        com.ezfinance.app.ui.navigation.Routes.GOALS,
        com.ezfinance.app.ui.navigation.Routes.LEDGER,
    )
    val informational: List<String> = listOf("Net savings", "Recent activity")
}

private fun money(values: Map<String, Double>): String = if (values.isEmpty()) {
    "—"
} else {
    values.entries.sortedBy { it.key }.joinToString(" · ") { (currency, amount) ->
        String.format(Locale.US, "%s %,.2f", currency, amount)
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    note: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val cardModifier = if (onClick != null) modifier.fillMaxWidth().clickable(onClick = onClick)
    else modifier.fillMaxWidth()
    EZCard(cardModifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProgressCard(
    title: String,
    items: List<ProgressItem>,
    emptyText: String,
    onClick: (() -> Unit)? = null,
) {
    val cardModifier = if (onClick != null) Modifier.fillMaxWidth().clickable(onClick = onClick)
    else Modifier.fillMaxWidth()
    EZCard(cardModifier) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (items.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium)
        } else {
            items.forEach { item ->
                Text("${item.name} · ${item.detail}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                LinearProgressIndicator(
                    progress = { (item.percent / 100.0).coerceIn(0.0, 1.0).toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
                Text(item.currency, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Kpis(snapshot: OverviewSnapshot, onNavigate: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard(
                "Total balance", money(snapshot.kpis.balanceByCurrency), "Across all accounts",
                modifier = Modifier.weight(1f),
            ) { onNavigate(com.ezfinance.app.ui.navigation.Routes.ACCOUNTS) }
            KpiCard(
                "Income", money(snapshot.kpis.incomeByCurrency), "This month",
                modifier = Modifier.weight(1f),
            ) { onNavigate(com.ezfinance.app.ui.navigation.Routes.TRANSACTIONS) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard(
                "Expenses", money(snapshot.kpis.expensesByCurrency), "This month",
                modifier = Modifier.weight(1f),
            ) { onNavigate(com.ezfinance.app.ui.navigation.Routes.TRANSACTIONS) }
            KpiCard(
                "Net savings", money(snapshot.kpis.netByCurrency), "Income − expenses",
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard(
                "You are owed", money(snapshot.kpis.owedByCurrency), "Open ledger balance",
                modifier = Modifier.weight(1f),
            ) { onNavigate(com.ezfinance.app.ui.navigation.Routes.LEDGER) }
            KpiCard(
                "You owe", money(snapshot.kpis.oweByCurrency), "Open ledger balance",
                modifier = Modifier.weight(1f),
            ) { onNavigate(com.ezfinance.app.ui.navigation.Routes.LEDGER) }
        }
        KpiCard(
            "Net group balance",
            money(snapshot.groupNets.associate { it.currency to it.amount }),
            "Your nets",
        ) { onNavigate(com.ezfinance.app.ui.navigation.Routes.GROUPS) }
    }
}

@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("Overview", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            TextButton(onClick = { onNavigate(com.ezfinance.app.ui.navigation.Routes.TRANSACTIONS) }) {
                Text("Add transaction")
            }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> Text("Nothing to show yet.", style = MaterialTheme.typography.bodyMedium)
            else -> {
                val snapshot = state.snapshot!!
                LazyColumn(Modifier.fillMaxSize().weight(1f)) {
                    item { Kpis(snapshot, onNavigate) }
                    item {
                        ProgressCard(
                            "Budget progress",
                            snapshot.budgets,
                            "No active budgets yet.",
                            onClick = { onNavigate(com.ezfinance.app.ui.navigation.Routes.BUDGET) },
                        )
                    }
                    item {
                        ProgressCard(
                            "Goal progress",
                            snapshot.goals,
                            "No active goals yet.",
                            onClick = { onNavigate(com.ezfinance.app.ui.navigation.Routes.GOALS) },
                        )
                    }
                    item {
                        EZCard {
                            Text("Recent activity", style = MaterialTheme.typography.titleMedium)
                            if (snapshot.activity.isEmpty()) {
                                Text("No recent activity.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    items(snapshot.activity, key = { it.id }) { item ->
                        EZCard {
                            Text(item.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(item.kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    item {
                        EZButton("View groups", onClick = { onNavigate(com.ezfinance.app.ui.navigation.Routes.GROUPS) })
                    }
                }
            }
        }
    }
}
