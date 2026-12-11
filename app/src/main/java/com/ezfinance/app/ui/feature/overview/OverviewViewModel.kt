package com.ezfinance.app.ui.feature.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.repository.OverviewCache
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.OverviewSnapshot
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class OverviewUiState(
    val snapshot: OverviewSnapshot? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    /** Selected period for income/spent/balances (step 36 month picker). */
    val month: YearMonth = YearMonth.now(),
    /** True when [snapshot] came from the persistent cache and may be stale. */
    val isStale: Boolean = false,
    /** True when a background refresh failed but cached data is shown. */
    val refreshFailed: Boolean = false,
    /** "HH:mm" of the last successful fetch shown in the cache caption. */
    val updatedLabel: String? = null,
    /** Privacy eye (Home money cards only); resets with the process. */
    val eyeHidden: Boolean = false,
)

class OverviewViewModel(
    private val repository: OverviewRepository,
    private val cache: OverviewCache? = null,
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: "anon"
    },
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(OverviewUiState(month = YearMonth.from(todayProvider())))
    val uiState: StateFlow<OverviewUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun load() = loadMonth(_uiState.value.month, forceRefresh = false)

    fun refresh() = loadMonth(_uiState.value.month, forceRefresh = true)

    fun selectMonth(month: YearMonth) {
        val clamped = clampMonth(month)
        if (clamped == _uiState.value.month) return
        loadMonth(clamped, forceRefresh = false)
    }

    fun stepMonth(delta: Long) = selectMonth(_uiState.value.month.plusMonths(delta))

    fun toggleEye() = _uiState.update { it.copy(eyeHidden = !it.eyeHidden) }

    private fun clampMonth(month: YearMonth): YearMonth {
        val max = YearMonth.from(todayProvider())
        val min = YearMonth.of(2020, 1)
        return when {
            month.isBefore(min) -> min
            month.isAfter(max) -> max
            else -> month
        }
    }

    private fun loadMonth(month: YearMonth, forceRefresh: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val clamped = clampMonth(month)
            val monthKey = clamped.toString()
            val uid = runCatching { userIdProvider() }.getOrDefault("anon")
            val cached = if (forceRefresh) null else cache?.read(uid, monthKey)
            val hasCurrentSnapshot = _uiState.value.snapshot != null && _uiState.value.month == clamped
            _uiState.update {
                it.copy(
                    month = clamped,
                    error = null,
                    refreshFailed = false,
                    isRefreshing = forceRefresh,
                    isLoading = cached == null && !hasCurrentSnapshot,
                    snapshot = when {
                        cached != null -> cached.snapshot
                        hasCurrentSnapshot -> it.snapshot
                        else -> null
                    },
                    isStale = cached != null,
                    updatedLabel = cached?.let { c -> c.fetchedAtMs }?.let { formatTime(it) } ?: it.updatedLabel,
                )
            }
            repository.load(clamped).fold(
                onSuccess = { snapshot ->
                    val nowMs = nowMsProvider()
                    cache?.write(uid, monthKey, snapshot, nowMs)
                    _uiState.update {
                        it.copy(
                            snapshot = snapshot,
                            isLoading = false,
                            isRefreshing = false,
                            isStale = false,
                            refreshFailed = false,
                            updatedLabel = formatTime(nowMs),
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        if (current.snapshot != null && current.month == clamped) {
                            current.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isStale = true,
                                refreshFailed = true,
                                error = null,
                            )
                        } else {
                            current.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = com.ezfinance.app.data.repository.userVisibleError(
                                    error,
                                    "Could not load the overview",
                                ),
                            )
                        }
                    }
                },
            )
        }
    }

    private fun formatTime(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)

    private companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}
