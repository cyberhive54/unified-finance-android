package com.ezfinance.app.ui.feature.notifications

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.unreadCount
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val items: List<NotificationRow> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
) {
    val unread: Int get() = unreadCount(items)
}

class NotificationsViewModel(
    private val repository: ActivityRepository = ActivityRepository(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.loadNotifications().fold(
                onSuccess = { items -> _uiState.update { it.copy(items = items, isLoading = false) } },
                onFailure = { throwable ->
                    _uiState.update {
                        it.copy(isLoading = false, error = throwable.message ?: "Could not load notifications")
                    }
                },
            )
        }
    }

    fun markRead(id: String) {
        viewModelScope.launch {
            repository.markRead(id)
            load()
        }
    }

    fun markAllRead() {
        val ids = _uiState.value.items.filter { it.readAt == null }.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.markAllRead(ids)
            load()
        }
    }
}

/** Bell destination: unread first, swipe-free tap-to-read, mark-all-read (plan §4). */
@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel = androidx.lifecycle.viewmodel.compose.viewModel { NotificationsViewModel() },
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.items.isEmpty() -> Text(
                "No notifications yet. New activity for you will appear here first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                EZButton(
                    "Mark all read (${state.unread})",
                    onClick = viewModel::markAllRead,
                    enabled = state.unread > 0,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                    items(state.items, key = { it.id }) { item ->
                        Pressable(onClick = { if (item.readAt == null) viewModel.markRead(item.id) }, modifier = Modifier.fillMaxWidth()) {
                            EZCard {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (item.readAt == null) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                item.body?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${item.kind.replace('_', ' ')} · ${item.createdAt.take(10)}" +
                                        if (item.readAt == null) " · unread" else "",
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
