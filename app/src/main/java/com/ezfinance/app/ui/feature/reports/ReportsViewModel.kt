package com.ezfinance.app.ui.feature.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.data.repository.ReportsRepository
import com.ezfinance.app.ui.common.DatePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportsUiState(
    val snapshot: ReportsSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val tab: String = ReportTabs.COMBINED,
    val preset: DatePreset = DatePreset.THIS_MONTH,
    val customFrom: String = "",
    val customTo: String = "",
    val displayCurrency: String = "USD",
    val showExport: Boolean = false,
    val exportMessage: String? = null,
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

class ReportsViewModel(
    private val repository: ReportsRepository,
    private val exporter: ExportRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        val request = _uiState.value
        viewModelScope.launch {
            repository.load(
                preset = request.preset,
                customFrom = request.customFrom.takeIf { it.isNotBlank() },
                customTo = request.customTo.takeIf { it.isNotBlank() },
                displayCurrency = request.displayCurrency,
            ).fold(
                onSuccess = { snapshot -> _uiState.update { it.copy(snapshot = snapshot, isLoading = false, error = null) } },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load reports")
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
        viewModelScope.launch {
            exporter.exportZip().fold(
                onSuccess = { bytes -> onReady(bytes) },
                onFailure = { failure ->
                    _uiState.update { it.copy(exportMessage = failure.message ?: "Export failed") }
                },
            )
        }
    }

    fun exportSaved() = _uiState.update { it.copy(exportMessage = "ZIP saved") }
}
