package com.ezfinance.app.ui.feature.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.data.repository.ReportsCache
import com.ezfinance.app.data.repository.ReportsRepository
import com.ezfinance.app.data.repository.reportsCacheKey
import com.ezfinance.app.ui.common.DatePreset
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ReportsUiState(
    val snapshot: ReportsSnapshot? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val tab: String = ReportTabs.COMBINED,
    val preset: DatePreset = DatePreset.THIS_MONTH,
    val customFrom: String = "",
    val customTo: String = "",
    val displayCurrency: String = "USD",
    val showExport: Boolean = false,
    val exportMessage: String? = null,
    /** True while the ZIP archive is being built (export sheet busy state). */
    val isExporting: Boolean = false,
    /** True when [snapshot] came from the persistent cache and may be stale. */
    val isStale: Boolean = false,
    val refreshFailed: Boolean = false,
    val updatedLabel: String? = null,
)

fun tabLabel(tab: String): String = when (tab) {
    ReportTabs.COMBINED -> "Combined"
    ReportTabs.PERSONAL -> "Personal finance"
    ReportTabs.LEDGER -> "Ledger"
    ReportTabs.GROUPS -> "Groups"
    else -> tab
}

fun presetLabel(preset: DatePreset): String = when (preset) {
    DatePreset.ALL -> "All dates"
    DatePreset.THIS_MONTH -> "This month"
    DatePreset.LAST_30_DAYS -> "Last 30 days"
    DatePreset.LAST_90_DAYS -> "Last 90 days"
    DatePreset.CUSTOM -> "Custom range"
}

/** Counts only; module amounts are never added into a combined total. */
fun reportSummary(tab: String, snapshot: ReportsSnapshot?): List<Pair<String, String>> {
    if (snapshot == null) return emptyList()
    return when (tab) {
        ReportTabs.COMBINED -> listOf(
            "Records" to snapshot.combined.sumOf { it.records }.toString(),
            "Sources" to snapshot.combined.size.toString(),
        )
        ReportTabs.PERSONAL -> listOf(
            "Transactions" to snapshot.personal.items.size.toString(),
            "Unconverted" to snapshot.personal.unconverted.toString(),
        )
        ReportTabs.LEDGER -> listOf(
            "Ledger entries" to snapshot.ledger.items.size.toString(),
            "Unconverted" to snapshot.ledger.unconverted.toString(),
        )
        ReportTabs.GROUPS -> listOf(
            "Expenses" to snapshot.groups.items.size.toString(),
            "Unconverted" to snapshot.groups.unconverted.toString(),
        )
        else -> emptyList()
    }
}

fun unconvertedMessage(count: Int): String? = if (count <= 0) null
else "$count row${if (count == 1) "" else "s"} could not be converted. No 1:1 fallback was applied."

/** One money-strip entry: a converted amount, or a plain count. */
data class StripEntry(
    val label: String,
    val amount: Double? = null,
    val count: Int? = null,
)

/**
 * Per-tab money strip (step 36): converted sums per direction. A direction
 * containing any unconverted row yields null (rendered "Unconverted")
 * instead of a partial sum presented as a total. Combined keeps using
 * [reportSummary] counts (module amounts are never summed together).
 */
fun reportStripValues(tab: String, snapshot: ReportsSnapshot?): List<StripEntry> {
    if (snapshot == null) return emptyList()
    fun sumOrNull(amounts: List<Double?>): Double? =
        if (amounts.any { it == null }) null else amounts.sumOf { it ?: 0.0 }
    return when (tab) {
        ReportTabs.PERSONAL -> {
            val income = sumOrNull(snapshot.personal.items.filter { it.row.type == "Income" }.map { it.amount })
            val spent = sumOrNull(snapshot.personal.items.filter { it.row.type == "Expense" }.map { it.amount })
            listOf(
                StripEntry("Income", income),
                StripEntry("Spent", spent),
                StripEntry("Net", if (income != null && spent != null) income - spent else null),
            )
        }
        ReportTabs.LEDGER -> {
            val gave = sumOrNull(snapshot.ledger.items.filter { it.row.typeLabel == "You Gave" }.map { it.amount })
            val got = sumOrNull(snapshot.ledger.items.filter { it.row.typeLabel == "You Got" }.map { it.amount })
            listOf(
                StripEntry("You gave", gave),
                StripEntry("You got", got),
                StripEntry("Net flow", if (gave != null && got != null) gave - got else null),
            )
        }
        ReportTabs.GROUPS -> {
            val spend = sumOrNull(snapshot.groups.items.map { it.amount })
            val settlements = (snapshot.combined.firstOrNull { it.key == "groups" }?.records
                ?: snapshot.groups.items.size) - snapshot.groups.items.size
            listOf(
                StripEntry("Shared spend", spend),
                StripEntry("Settlements", count = settlements.coerceAtLeast(0)),
                StripEntry("Records", count = snapshot.groups.items.size),
            )
        }
        else -> emptyList()
    }
}

class ReportsViewModel(
    private val repository: ReportsRepository,
    private val exporter: ExportRepository,
    private val cache: ReportsCache? = null,
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: "anon"
    },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var lastKey: String? = null

    fun load() = loadInternal(forceRefresh = false)

    fun refresh() = loadInternal(forceRefresh = true)

    private fun loadInternal(forceRefresh: Boolean) {
        val request = _uiState.value
        val preset = request.preset
        val from = request.customFrom.takeIf { it.isNotBlank() }
        val to = request.customTo.takeIf { it.isNotBlank() }
        val currency = request.displayCurrency
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val uid = runCatching { userIdProvider() }.getOrDefault("anon")
            val key = reportsCacheKey(uid, preset, from, to, currency)
            val cached = if (forceRefresh) null else cache?.read(uid, preset, from, to, currency)
            val hasCurrent = _uiState.value.snapshot != null && lastKey == key
            _uiState.update {
                it.copy(
                    error = null,
                    refreshFailed = false,
                    isRefreshing = forceRefresh,
                    isLoading = cached == null && !hasCurrent,
                    snapshot = when {
                        cached != null -> cached.snapshot
                        hasCurrent -> it.snapshot
                        else -> null
                    },
                    isStale = cached != null && !forceRefresh,
                    updatedLabel = cached?.let { c -> formatTime(c.fetchedAtMs) } ?: it.updatedLabel,
                )
            }
            lastKey = key
            repository.load(preset, from, to, currency).fold(
                onSuccess = { snapshot ->
                    val nowMs = nowMsProvider()
                    cache?.write(uid, preset, from, to, currency, snapshot, nowMs)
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
                onFailure = { failure ->
                    _uiState.update { current ->
                        if (current.snapshot != null) {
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
                                error = failure.message ?: "Could not load reports",
                            )
                        }
                    }
                },
            )
        }
    }

    fun selectTab(tab: String) = _uiState.update { it.copy(tab = tab) }
    fun selectPreset(preset: DatePreset) {
        _uiState.update { it.copy(preset = preset) }
        load()
    }
    fun onCustomFrom(value: String) = _uiState.update { it.copy(customFrom = value, preset = DatePreset.CUSTOM) }
    fun onCustomTo(value: String) = _uiState.update { it.copy(customTo = value, preset = DatePreset.CUSTOM) }
    fun selectCurrency(currency: String) {
        _uiState.update { it.copy(displayCurrency = currency) }
        load()
    }
    fun toggleExport() = _uiState.update { it.copy(showExport = !it.showExport, exportMessage = null) }

    /** One exporter only; the caller supplies the destination URI from the system file picker. */
    fun exportZip(onReady: (ByteArray) -> Unit) {
        if (_uiState.value.isExporting) return
        _uiState.update { it.copy(isExporting = true, exportMessage = null) }
        viewModelScope.launch {
            exporter.exportZip().fold(
                onSuccess = { bytes ->
                    _uiState.update { it.copy(isExporting = false) }
                    onReady(bytes)
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isExporting = false, exportMessage = failure.message ?: "Export failed") }
                },
            )
        }
    }

    fun exportSaved() = _uiState.update { it.copy(exportMessage = "ZIP saved", isExporting = false) }

    private fun formatTime(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)

    private companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}
