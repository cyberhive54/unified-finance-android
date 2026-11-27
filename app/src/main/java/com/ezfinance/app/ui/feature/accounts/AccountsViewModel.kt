package com.ezfinance.app.ui.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.validateAccountInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val totalByCurrency: Map<String, Double> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showCreate: Boolean = false,
    val name: String = "",
    val type: String = "checking",
    val currency: String = "USD",
    val opening: String = "0",
    val formError: String? = null,
    val isSaving: Boolean = false,
)

class AccountsViewModel(private val repository: AccountsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountsUiState())
    val uiState: StateFlow<AccountsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val result = repository.load()
            _uiState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            accounts = it.accounts,
                            totalByCurrency = it.totalByCurrency,
                            isLoading = false,
                            error = null,
                        )
                    },
                    onFailure = { state.copy(isLoading = false, error = it.message ?: "Could not load accounts") },
                )
            }
        }
    }

    fun openCreate() = _uiState.update {
        it.copy(showCreate = true, name = "", type = "checking", currency = "USD", opening = "0", formError = null)
    }

    fun closeCreate() = _uiState.update { it.copy(showCreate = false, formError = null) }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, formError = null) }

    fun onTypeChange(value: String) = _uiState.update { it.copy(type = value, formError = null) }

    fun onCurrencyChange(value: String) = _uiState.update { it.copy(currency = value, formError = null) }

    fun onOpeningChange(value: String) = _uiState.update { it.copy(opening = value, formError = null) }

    fun create() {
        val state = _uiState.value
        val opening = state.opening.toDoubleOrNull()
        val message = validateAccountInput(state.name, state.type, state.currency)
            ?: if (opening == null) "Opening balance must be a number" else null
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = repository.create(
                AccountInput(
                    name = state.name,
                    type = state.type,
                    currency = state.currency,
                    openingBalance = opening ?: 0.0,
                ),
            )
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, showCreate = false) }
                    load()
                },
                onFailure = {
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = it.message ?: "Could not create account")
                    }
                },
            )
        }
    }
}
