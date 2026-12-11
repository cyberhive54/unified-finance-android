package com.ezfinance.app.ui.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.LedgerFilter
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerItem
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.LedgerSnapshot
import com.ezfinance.app.data.repository.filterLedgerEntries
import com.ezfinance.app.data.repository.validateLedgerInput
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.resolveDateRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface LedgerDrawer {
    data object None : LedgerDrawer
    data class Entry(val id: String? = null) : LedgerDrawer
    data class BulkDelete(val ids: Set<String>) : LedgerDrawer
}

data class LedgerUiState(
    val snapshot: LedgerSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val searchIn: String = "all",
    val type: String = "all",
    val filterContactId: String? = null,
    val preset: DatePreset = DatePreset.THIS_MONTH,
    val customFrom: String = "",
    val customTo: String = "",
    val sort: String = "recent",
    val page: Int = 0,
    val pageSize: Int = 20,
    val selected: Set<String> = emptySet(),
    val drawer: LedgerDrawer = LedgerDrawer.None,
    val direction: String = "out",
    val amount: String = "",
    val contactId: String = "",
    val date: String = "",
    val description: String = "",
    val notes: String = "",
    val reason: String = "",
    val formError: String? = null,
    val isSaving: Boolean = false,
    val today: String = LocalDate.now().toString(),
)

/** Quick-add preselects You Gave (in) or You Got (out) before the drawer opens. */
fun quickAdd(state: LedgerUiState, direction: String): LedgerUiState = state.copy(
    drawer = LedgerDrawer.Entry(null),
    direction = direction,
    amount = "",
    date = "",
    description = "",
    notes = "",
    formError = null,
)

fun visibleItems(snapshot: LedgerSnapshot?, state: LedgerUiState, today: String): List<LedgerItem> {
    if (snapshot == null) return emptyList()
    val range = resolveDateRange(state.preset, today, state.customFrom, state.customTo)
    val rows = filterLedgerEntries(
        snapshot.items.map { it.row },
        snapshot.contacts,
        LedgerFilter(state.query, state.searchIn, state.type, state.filterContactId, range, state.sort),
    )
    val byId = snapshot.items.associateBy { it.row.id }
    return rows.mapNotNull { byId[it.id] }
}

fun pageOf(items: List<LedgerItem>, page: Int, pageSize: Int): List<LedgerItem> =
    items.drop((page.coerceAtLeast(0)) * pageSize.coerceAtLeast(1)).take(pageSize.coerceAtLeast(1))

fun toggleSelection(selected: Set<String>, id: String): Set<String> =
    if (id in selected) selected - id else selected + id

fun kpiText(values: Map<String, Double>): String = money(values)

fun formInput(state: LedgerUiState) = LedgerInput(
    amount = state.amount.toDoubleOrNull() ?: 0.0,
    direction = state.direction,
    contactId = state.contactId.takeIf { it.isNotBlank() },
    date = state.date,
    description = state.description,
    notes = state.notes.takeIf { it.isNotBlank() },
)

fun validateForm(state: LedgerUiState): String? {
    if (state.amount.toDoubleOrNull() == null) return "Amount must be a number"
    return validateLedgerInput(formInput(state))
}

class LedgerViewModel(private val repository: LedgerRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LedgerUiState())
    val uiState: StateFlow<LedgerUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot -> _uiState.update { it.copy(snapshot = snapshot, isLoading = false, error = null) } },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load the ledger")
                    }
                },
            )
        }
    }

    fun onQuery(value: String) = _uiState.update { it.copy(query = value, page = 0) }
    fun onSearchIn(value: String) = _uiState.update { it.copy(searchIn = value, page = 0) }
    fun onType(value: String) = _uiState.update { it.copy(type = value, page = 0) }
    fun onContact(value: String?) = _uiState.update { it.copy(filterContactId = value, page = 0) }
    fun onPreset(value: DatePreset) = _uiState.update { it.copy(preset = value, page = 0) }
    fun onCustomFrom(value: String) = _uiState.update { it.copy(customFrom = value, preset = DatePreset.CUSTOM, page = 0) }
    fun onCustomTo(value: String) = _uiState.update { it.copy(customTo = value, preset = DatePreset.CUSTOM, page = 0) }
    fun onSort(value: String) = _uiState.update { it.copy(sort = value, page = 0) }
    fun nextPage() = _uiState.update { it.copy(page = it.page + 1) }
    fun previousPage() = _uiState.update { it.copy(page = (it.page - 1).coerceAtLeast(0)) }
    fun toggle(id: String) = _uiState.update { it.copy(selected = toggleSelection(it.selected, id)) }

    fun quickAdd(direction: String) = _uiState.update { quickAdd(it, direction) }
    fun openEntry(item: LedgerItem?) = _uiState.update {
        it.copy(
            drawer = LedgerDrawer.Entry(item?.row?.id),
            direction = item?.row?.direction ?: "out",
            amount = item?.row?.amount?.toString().orEmpty(),
            contactId = item?.row?.contactId.orEmpty(),
            date = item?.row?.date.orEmpty(),
            description = item?.row?.description.orEmpty(),
            notes = item?.row?.notes.orEmpty(),
            formError = null,
        )
    }
    /** Voice/scan prefill: opens the existing entry drawer with parsed fields (all editable). */
    fun openPrefilled(amount: String, direction: String, contactId: String, description: String, date: String) {
        _uiState.update {
            it.copy(
                drawer = LedgerDrawer.Entry(null),
                direction = direction,
                amount = amount,
                contactId = contactId,
                date = date,
                description = description,
                notes = "",
                formError = null,
            )
        }
    }

    fun openBulkDelete() = _uiState.update {
        it.copy(drawer = LedgerDrawer.BulkDelete(it.selected), reason = "", formError = null)
    }
    fun closeDrawer() = _uiState.update { it.copy(drawer = LedgerDrawer.None, formError = null) }

    fun onAmount(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onDirection(value: String) = _uiState.update { it.copy(direction = value, formError = null) }
    fun onFormContact(value: String) = _uiState.update { it.copy(contactId = value, formError = null) }
    fun onDate(value: String) = _uiState.update { it.copy(date = value, formError = null) }
    fun onDescription(value: String) = _uiState.update { it.copy(description = value, formError = null) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value) }
    fun onReason(value: String) = _uiState.update { it.copy(reason = value) }

    fun save() {
        val state = _uiState.value
        val message = validateForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = formInput(state)
        val editing = (state.drawer as? LedgerDrawer.Entry)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = LedgerDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not save entry") }
                },
            )
        }
    }

    fun deleteSelected() {
        val ids = (_uiState.value.drawer as? LedgerDrawer.BulkDelete)?.ids.orEmpty()
        if (ids.isEmpty()) return
        val reason = _uiState.value.reason.ifBlank { "Deleted from ledger" }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(ids.toList(), reason).fold(
                onSuccess = {
                    _uiState.update { current ->
                        current.copy(isSaving = false, drawer = LedgerDrawer.None, selected = emptySet())
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not delete entries") }
                },
            )
        }
    }
}
