package com.ezfinance.app.ui.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.AnalyticsResult
import com.ezfinance.app.data.repository.analyticsPercentChange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

data class AnalyticsKpis(
    val income: Double,
    val expenses: Double,
    val savingsRate: Double,
    val net: Double,
    val deltas: Map<String, Double?>,
)

data class AnalyticsUiState(
    val result: AnalyticsResult? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val month: Int = LocalDate.now().monthValue,
    val year: Int = LocalDate.now().year,
    val showTable: Boolean = false,
    val today: LocalDate = LocalDate.now(),
)

/** A fall smaller than a tenth never rounds into a positive zero. */
fun formatDelta(change: Double?, unit: String = "%"): String? {
    if (change == null) return null
    val value = if (change < 0.0 && change > -0.05) -0.1 else change
    return "${if (value > 0) "+" else ""}${String.format(Locale.US, "%.1f", value)}$unit"
}

fun yearOptions(dataYears: List<Int>, anchorYear: Int, selectedYear: Int): List<Int> =
    (dataYears + anchorYear + selectedYear).distinct().sorted()

fun analyticsKpis(result: AnalyticsResult): AnalyticsKpis {
    val current = result.monthly.lastOrNull()
    val previous = result.monthly.dropLast(1).lastOrNull()
    val income = current?.income ?: 0.0
    val expenses = current?.expenses ?: 0.0
    val previousIncome = previous?.income ?: 0.0
    val previousExpenses = previous?.expenses ?: 0.0
    val rate = if (income > 0) (income - expenses) / income * 100.0 else 0.0
    val previousRate = if (previousIncome > 0) (previousIncome - previousExpenses) / previousIncome * 100.0 else 0.0
    return AnalyticsKpis(
        income = income,
        expenses = expenses,
        savingsRate = rate,
        net = income - expenses,
        deltas = mapOf(
            "income" to analyticsPercentChange(income, previousIncome),
            "expenses" to analyticsPercentChange(expenses, previousExpenses),
            "savingsRate" to analyticsPercentChange(rate, previousRate),
            "net" to analyticsPercentChange(income - expenses, previousIncome - previousExpenses),
        ),
    )
}

fun monthLabel(month: Int): String =
    Month.of(month).getDisplayName(TextStyle.FULL, Locale.US)

class AnalyticsViewModel(private val repository: AnalyticsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyticsUiState())
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        val anchorRequest = _uiState.value
        viewModelScope.launch {
            repository.load(LocalDate.of(anchorRequest.year, anchorRequest.month, 1)).fold(
                onSuccess = { result -> _uiState.update { it.copy(result = result, isLoading = false, error = null) } },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load analytics")
                    }
                },
            )
        }
    }

    fun selectMonth(month: Int) = _uiState.update { it.copy(month = month) }.let { load() }
    fun selectYear(year: Int) = _uiState.update { it.copy(year = year) }.let { load() }
    fun toggleTable() = _uiState.update { it.copy(showTable = !it.showTable) }
}
