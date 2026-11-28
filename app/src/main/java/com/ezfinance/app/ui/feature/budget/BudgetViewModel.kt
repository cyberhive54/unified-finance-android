package com.ezfinance.app.ui.feature.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.RolloverPreview
import com.ezfinance.app.data.repository.nextPeriodRange
import com.ezfinance.app.data.repository.rolloverPreview
import com.ezfinance.app.data.repository.validateBudgetInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class BudgetTab(val key: String) { ACTIVE("active"), HISTORY("history") }

sealed interface BudgetDrawer {
    data object None : BudgetDrawer
    data object Create : BudgetDrawer
    data class Edit(val id: String) : BudgetDrawer
    data class View(val id: String) : BudgetDrawer
    data class History(val id: String) : BudgetDrawer
    data class Rollover(val id: String) : BudgetDrawer
}

data class BudgetKpis(
    val budgeted: Map<String, Double>,
    val spent: Map<String, Double>,
    val remaining: Map<String, Double>,
    val overCount: Int,
)

data class BudgetUiState(
    val snapshot: BudgetSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val tab: String = BudgetTab.ACTIVE.key,
    val drawer: BudgetDrawer = BudgetDrawer.None,
    val name: String = "",
    val amount: String = "",
    val currency: String = "USD",
    val period: String = "monthly",
    val startDate: String = "",
    val endDate: String = "",
    val categoryId: String = "",
    val parentId: String = "",
    val notes: String = "",
    val rolloverEnabled: Boolean = false,
    val recurring: Boolean = false,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val rolloverAmount: String = "",
    val rolloverPreview: RolloverPreview? = null,
    val today: String = LocalDate.now().toString(),
)

/** Pure projection: amounts stay separated by currency, never summed across currencies. */
fun budgetKpis(snapshot: BudgetSnapshot): BudgetKpis {
    val budgeted = LinkedHashMap<String, Double>()
    val spent = LinkedHashMap<String, Double>()
    var over = 0
    for (item in snapshot.active) {
        val currency = item.budget.currency
        budgeted[currency] = (budgeted[currency] ?: 0.0) + item.budget.amount
        spent[currency] = (spent[currency] ?: 0.0) + item.spent
        if (item.spent > item.budget.amount) over++
    }
    return BudgetKpis(
        budgeted = budgeted,
        spent = spent,
        remaining = budgeted.mapValues { (currency, amount) -> amount - (spent[currency] ?: 0.0) },
        overCount = over,
    )
}

fun itemsForTab(snapshot: BudgetSnapshot?, tab: String): List<BudgetItem> = when (tab) {
    BudgetTab.HISTORY.key -> snapshot?.history ?: emptyList()
    else -> snapshot?.active ?: emptyList()
}

fun budgetInputFrom(state: BudgetUiState): BudgetInput? {
    val amount = state.amount.toDoubleOrNull() ?: return null
    return BudgetInput(
        name = state.name.trim(),
        amount = amount,
        currency = state.currency.trim(),
        period = state.period,
        startDate = state.startDate.trim().takeIf { it.isNotBlank() },
        endDate = state.endDate.trim().takeIf { it.isNotBlank() },
        categoryId = state.categoryId.trim().takeIf { it.isNotBlank() },
        parentId = state.parentId.trim().takeIf { it.isNotBlank() },
        rollover = state.rolloverEnabled,
        recurring = state.recurring,
        notes = state.notes.trim().takeIf { it.isNotBlank() },
    )
}

fun validateBudgetForm(state: BudgetUiState): String? {
    if (state.amount.toDoubleOrNull() == null) return "Amount must be a number"
    val input = budgetInputFrom(state) ?: return "Amount must be a number"
    return validateBudgetInput(input)
}

/** Preview is pure and instant: no write, no coroutine, no stale result on every keystroke. */
fun rolloverPreviewFrom(state: BudgetUiState, id: String): RolloverPreview? {
    val item = state.snapshot?.active?.firstOrNull { it.budget.id == id } ?: return null
    val rollover = state.rolloverAmount.toDoubleOrNull() ?: return null
    return rolloverPreview(item.budget, item.spent, rollover, nextPeriodRange(item.budget, state.today))
}

class BudgetViewModel(private val repository: BudgetRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(BudgetUiState())
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot -> _uiState.update { it.copy(snapshot = snapshot, isLoading = false, error = null) } },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load budgets")
                    }
                },
            )
        }
    }

    fun selectTab(tab: String) = _uiState.update { it.copy(tab = tab) }

    fun openCreate() = _uiState.update {
        it.copy(
            drawer = BudgetDrawer.Create,
            name = "", amount = "", currency = "USD", period = "monthly",
            startDate = "", endDate = "", categoryId = "", parentId = "", notes = "",
            rolloverEnabled = false, recurring = false, formError = null,
        )
    }

    fun openEdit(item: BudgetItem) = _uiState.update {
        it.copy(
            drawer = BudgetDrawer.Edit(item.budget.id),
            name = item.budget.name,
            amount = item.budget.amount.toString(),
            currency = item.budget.currency,
            period = item.budget.period,
            startDate = item.budget.startDate.orEmpty(),
            endDate = item.budget.endDate.orEmpty(),
            categoryId = item.budget.categoryId.orEmpty(),
            parentId = item.budget.parentId.orEmpty(),
            notes = item.budget.notes.orEmpty(),
            rolloverEnabled = item.budget.rollover,
            recurring = item.budget.recurring,
            formError = null,
        )
    }

    fun openView(id: String) = _uiState.update { it.copy(drawer = BudgetDrawer.View(id)) }
    fun openHistory(id: String) = _uiState.update { it.copy(drawer = BudgetDrawer.History(id)) }

    fun openRollover(id: String) = _uiState.update {
        it.copy(drawer = BudgetDrawer.Rollover(id), rolloverAmount = "0", rolloverPreview = null)
    }

    fun closeDrawer() = _uiState.update {
        it.copy(drawer = BudgetDrawer.None, formError = null, rolloverPreview = null)
    }

    fun onName(value: String) = _uiState.update { it.copy(name = value, formError = null) }
    fun onAmount(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onCurrency(value: String) = _uiState.update { it.copy(currency = value, formError = null) }
    fun onPeriod(value: String) = _uiState.update { it.copy(period = value, formError = null) }
    fun onStartDate(value: String) = _uiState.update { it.copy(startDate = value, formError = null) }
    fun onEndDate(value: String) = _uiState.update { it.copy(endDate = value, formError = null) }
    fun onCategoryId(value: String) = _uiState.update { it.copy(categoryId = value, formError = null) }
    fun onParentId(value: String) = _uiState.update { it.copy(parentId = value, formError = null) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value, formError = null) }
    fun onRolloverEnabled(value: Boolean) = _uiState.update { it.copy(rolloverEnabled = value) }
    fun onRecurring(value: Boolean) = _uiState.update { it.copy(recurring = value) }

    fun onRolloverAmount(value: String) = _uiState.update { state ->
        val id = (state.drawer as? BudgetDrawer.Rollover)?.id
        state.copy(rolloverAmount = value, rolloverPreview = id?.let { rolloverPreviewFrom(state.copy(rolloverAmount = value), it) })
    }

    fun save() {
        val state = _uiState.value
        val message = validateBudgetForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = budgetInputFrom(state) ?: return
        val editing = (state.drawer as? BudgetDrawer.Edit)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, drawer = BudgetDrawer.None) }
                    load()
                },
                onFailure = {
                    _uiState.update { current -> current.copy(isSaving = false, formError = it.message ?: "Could not save budget") }
                },
            )
        }
    }

    fun remove(id: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(id).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, drawer = BudgetDrawer.None) }
                    load()
                },
                onFailure = {
                    _uiState.update { current -> current.copy(isSaving = false, formError = it.message ?: "Could not remove budget") }
                },
            )
        }
    }

    fun applyRollover(id: String) {
        val rollover = _uiState.value.rolloverAmount.toDoubleOrNull()
        if (rollover == null) {
            _uiState.update { it.copy(formError = "Rollover must be a number") }
            return
        }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.rollover(id, rollover).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = BudgetDrawer.None, rolloverPreview = null) }
                    load()
                },
                onFailure = {
                    _uiState.update { current -> current.copy(isSaving = false, formError = it.message ?: "Could not roll over budget") }
                },
            )
        }
    }
}
