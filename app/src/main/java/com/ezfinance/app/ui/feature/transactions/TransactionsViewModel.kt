package com.ezfinance.app.ui.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.TransactionInput
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.filterTransactions
import com.ezfinance.app.data.repository.validateTransactionInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TransactionsUiState(
    val allItems: List<TransactionItem> = emptyList(),
    val visibleItems: List<TransactionItem> = emptyList(),
    val accounts: List<AccountRow> = emptyList(),
    val categories: List<CategoryRow> = emptyList(),
    val query: String = "",
    val direction: String = "all",
    val accountFilter: String = "",
    val categoryFilter: String = "",
    val fromDate: String = "",
    val toDate: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val showFilters: Boolean = false,
    val showAdd: Boolean = false,
    val description: String = "",
    val amount: String = "",
    val newDirection: String = "out",
    val date: String = "",
    val accountId: String = "",
    val categoryId: String = "",
    val formError: String? = null,
    val isSaving: Boolean = false,
    /** Non-null when the add drawer is editing this transaction instead of creating. */
    val editingId: String? = null,
)

/** Pure view projection: the same filtering runs in tests without Compose. */
fun visibleFor(state: TransactionsUiState): List<TransactionItem> = filterTransactions(
    state.allItems,
    state.query,
    state.direction,
    state.accountFilter,
    state.categoryFilter,
    state.fromDate,
    state.toDate,
)

class TransactionsViewModel(private val repository: TransactionsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    private fun refreshFilters() = _uiState.update { it.copy(visibleItems = visibleFor(it)) }

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot ->
                    _uiState.update { state ->
                        val next = state.copy(
                            allItems = snapshot.items,
                            accounts = snapshot.accounts,
                            categories = snapshot.categories,
                            isLoading = false,
                            error = null,
                        )
                        next.copy(visibleItems = visibleFor(next))
                    }
                },
                onFailure = {
                    _uiState.update { state -> state.copy(isLoading = false, error = it.message ?: "Could not load transactions") }
                },
            )
        }
    }

    fun onQueryChange(value: String) = _uiState.update { it.copy(query = value) }.let { refreshFilters() }
    fun onDirectionFilter(value: String) = _uiState.update { it.copy(direction = value) }.let { refreshFilters() }
    fun onAccountFilter(value: String) = _uiState.update { it.copy(accountFilter = value) }.let { refreshFilters() }
    fun onCategoryFilter(value: String) = _uiState.update { it.copy(categoryFilter = value) }.let { refreshFilters() }
    fun onFromDate(value: String) = _uiState.update { it.copy(fromDate = value) }.let { refreshFilters() }
    fun onToDate(value: String) = _uiState.update { it.copy(toDate = value) }.let { refreshFilters() }
    fun toggleFilters() = _uiState.update { it.copy(showFilters = !it.showFilters) }

    fun openAdd() = _uiState.update {
        it.copy(
            showAdd = true, editingId = null, description = "", amount = "", newDirection = "out",
            date = "", accountId = "", categoryId = "", formError = null,
        )
    }

    /** Voice/duplicate prefill: opens the existing add drawer with parsed fields (all editable). */
    fun openPrefilled(
        description: String,
        amount: Double?,
        direction: String,
        date: String,
        accountIdHint: String? = null,
        categoryHint: String? = null,
    ) {
        val state = _uiState.value
        val accountId = accountIdHint?.takeIf { id -> state.accounts.any { it.id == id } }
            ?: state.accounts.firstOrNull()?.id.orEmpty()
        val categoryId = categoryHint?.let { hint ->
            state.categories.firstOrNull { it.name.equals(hint, ignoreCase = true) }?.id
        }.orEmpty()
        _uiState.update {
            it.copy(
                showAdd = true,
                editingId = null,
                description = description,
                amount = amount?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }.orEmpty(),
                newDirection = direction,
                date = date,
                accountId = accountId,
                categoryId = categoryId,
                formError = null,
            )
        }
    }

    fun openEdit(item: TransactionItem) {
        _uiState.update {
            it.copy(
                showAdd = true,
                editingId = item.id,
                description = item.description,
                amount = if (item.amount % 1.0 == 0.0) item.amount.toLong().toString() else item.amount.toString(),
                newDirection = item.direction,
                date = item.date,
                accountId = item.accountId.orEmpty(),
                categoryId = item.categoryId.orEmpty(),
                formError = null,
            )
        }
    }

    fun closeAdd() = _uiState.update { it.copy(showAdd = false, editingId = null, formError = null) }

    fun softDelete(id: String) {
        viewModelScope.launch {
            repository.softDelete(id)
            load()
        }
    }

    fun onDescriptionChange(value: String) = _uiState.update { it.copy(description = value, formError = null) }
    fun onAmountChange(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onNewDirectionChange(value: String) = _uiState.update { it.copy(newDirection = value) }
    fun onDateChange(value: String) = _uiState.update { it.copy(date = value, formError = null) }
    fun onAccountChange(value: String) = _uiState.update { it.copy(accountId = value, formError = null) }
    fun onCategoryChange(value: String) = _uiState.update { it.copy(categoryId = value) }

    fun create() {
        val state = _uiState.value
        val amount = state.amount.toDoubleOrNull()
        val message = validateTransactionInput(state.description, amount ?: 0.0, state.accountId, state.date, state.newDirection)
            ?: if (amount == null) "Amount must be a number" else null
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val input = TransactionInput(
                description = state.description,
                amount = amount ?: 0.0,
                direction = state.newDirection,
                date = state.date,
                accountId = state.accountId,
                categoryId = state.categoryId.takeIf { it.isNotBlank() },
            )
            val result = if (state.editingId != null) {
                repository.update(state.editingId, input)
            } else {
                repository.create(input).map { Unit }
            }
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, showAdd = false, editingId = null) }
                    load()
                },
                onFailure = {
                    _uiState.update { current -> current.copy(isSaving = false, formError = it.message ?: "Could not save transaction") }
                },
            )
        }
    }
}
