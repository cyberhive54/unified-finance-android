package com.ezfinance.app.ui.feature.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GroupsUiState(
    val groups: List<GroupSummary> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val selectedId: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
) {
    val selected: GroupSummary? get() = groups.firstOrNull { it.id == selectedId }
}

class GroupsViewModel(
    private val repository: GroupsRepository,
    private val contactsRepository: ContactsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupsUiState())
    val uiState: StateFlow<GroupsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { groups ->
                    val names = runCatching { contactsRepository.load().getOrThrow().contacts.associate { it.contact.id to it.contact.name } }
                        .getOrDefault(emptyMap())
                    _uiState.update { current ->
                        current.copy(
                            groups = groups,
                            memberNames = names,
                            isLoading = false,
                            error = null,
                            selectedId = groups.firstOrNull { it.id == current.selectedId }?.id,
                        )
                    }
                },
                onFailure = {
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = it.message ?: "Could not load groups")
                    }
                },
            )
        }
    }

    fun select(id: String) = _uiState.update { it.copy(selectedId = if (it.selectedId == id) null else id) }
}
