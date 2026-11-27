package com.ezfinance.app.ui.feature.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.OverviewSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OverviewUiState(
    val snapshot: OverviewSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class OverviewViewModel(private val repository: OverviewRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(OverviewUiState())
    val uiState: StateFlow<OverviewUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot ->
                    _uiState.update { current ->
                        current.copy(snapshot = snapshot, isLoading = false, error = null)
                    }
                },
                onFailure = {
                    _uiState.update { state -> state.copy(isLoading = false, error = it.message ?: "Could not load the overview") }
                },
            )
        }
    }
}
