package com.ezfinance.app.ui.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.repository.ActivityFeed
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.notificationCategory
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

val historyCategories = listOf("all", "expenses", "settlements", "comments", "members", "other")

fun historyCategoryLabel(category: String): String = when (category) {
    "all" -> "All"
    "expenses" -> "Expenses"
    "settlements" -> "Settlements"
    "comments" -> "Comments"
    "members" -> "Members"
    else -> "Other"
}

fun filterHistory(rows: List<ActivityRow>, category: String): List<ActivityRow> =
    if (category == "all") rows else rows.filter { notificationCategory(it.kind) == category }

data class HistoryUiState(
    val feed: ActivityFeed? = null,
    val category: String = "all",
    val isLoading: Boolean = false,
    val error: String? = null,
)

class HistoryViewModel(
    private val repository: ActivityRepository = ActivityRepository(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.loadActivity().fold(
                onSuccess = { feed -> _uiState.update { it.copy(feed = feed, isLoading = false) } },
                onFailure = { throwable ->
                    _uiState.update {
                        it.copy(isLoading = false, error = throwable.message ?: "Could not load history")
                    }
                },
            )
        }
    }

    fun selectCategory(category: String) = _uiState.update { it.copy(category = category) }
}

/** Dashboard → History: the full audit feed, filterable by category with counts. */
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = androidx.lifecycle.viewmodel.compose.viewModel { HistoryViewModel() },
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EZPillRow(
            options = historyCategories,
            selected = state.category,
            onSelect = viewModel::selectCategory,
            label = { historyCategoryLabel(it) },
            badgeFor = { category ->
                val counts = state.feed?.categoryCounts ?: return@EZPillRow null
                if (category == "all") counts.values.sum() else counts[category]
            },
        )
        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.feed == null -> Text(
                "No history to show yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                val rows = filterHistory(state.feed!!.rows, state.category)
                if (rows.isEmpty()) {
                    Text(
                        "Nothing in this category yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().weight(1f),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                     contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                        items(rows, key = { it.id }) { row ->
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
            }
        }
    }
}
