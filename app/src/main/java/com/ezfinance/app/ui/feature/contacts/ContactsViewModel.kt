package com.ezfinance.app.ui.feature.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.ContactActivity
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ContactsSnapshot
import com.ezfinance.app.data.repository.ScoredContact
import com.ezfinance.app.data.repository.smartSearchContacts
import com.ezfinance.app.data.repository.sortContacts
import com.ezfinance.app.ui.common.TrendPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class ContactView(val key: String) {
    CARD("card"),
    LIST("list"),
    GRID("grid"),
}

sealed interface ContactDrawer {
    data object None : ContactDrawer
    data class Form(val id: String? = null) : ContactDrawer
    data class Detail(val id: String) : ContactDrawer
    data class Delete(val id: String) : ContactDrawer
}

data class ContactsUiState(
    val snapshot: ContactsSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val sort: String = ContactSort.RELEVANCE.key,
    val view: String = ContactView.CARD.key,
    val drawer: ContactDrawer = ContactDrawer.None,
    val name: String = "",
    val type: String = "other",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val notes: String = "",
    val reason: String = "",
    val photoUrl: String = "",
    val formError: String? = null,
    val isSaving: Boolean = false,
    val entries: List<TransactionRow> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

/** Search highlighting: the matched run is emitted first, then the remainder. */
fun highlightSegments(text: String, query: String): List<Pair<String, Boolean>> {
    val needle = query.trim()
    if (needle.isBlank()) return listOf(text to false)
    val index = text.lowercase().indexOf(needle.lowercase())
    if (index < 0) return listOf(text to false)
    val matched = text.substring(index, index + needle.length)
    val rest = text.substring(index + needle.length)
    return buildList {
        add(matched to true)
        if (rest.isNotEmpty()) add(rest to false)
    }
}

fun sortLabel(sort: String): String = "Sort: $sort"

private val SORT_LABELS = mapOf(
    "relevance" to "Relevance", "name-asc" to "Name A–Z", "name-desc" to "Name Z–A",
    "added-desc" to "Newest added", "added-asc" to "Oldest added",
    "balance-desc" to "Balance high–low", "balance-asc" to "Balance low–high",
    "recent-desc" to "Most recent", "recent-asc" to "Oldest activity",
)

fun sortDisplayLabel(sort: String): String = SORT_LABELS[sort] ?: "Sort"

fun viewLabel(view: String): String = when (view) {
    "card" -> "Cards"
    "list" -> "List"
    "grid" -> "Grid"
    else -> view
}

fun avatarInitial(name: String): String =
    name.trim().firstOrNull()?.uppercase() ?: "?"

/** Six months ending at the anchor; the snapshot is applied once per entry. */
fun contactTrend(entries: List<TransactionRow>, contactId: String, anchor: LocalDate): List<TrendPoint> {
    val months = (5 downTo 0).map { anchor.withDayOfMonth(1).minusMonths(it.toLong()) }
    return months.map { month ->
        val prefix = month.toString().take(7)
        val rows = entries.filter { it.contactId == contactId && it.date.startsWith(prefix) && it.deletedAt == null }
        var income = 0.0
        var expenses = 0.0
        rows.forEach { row ->
            val rate = if (row.currency == "USD") 1.0 else row.fxRateToUsd.takeIf { it > 0 } ?: return@forEach
            if (row.direction == "in") income += row.amount * rate else expenses += row.amount * rate
        }
        TrendPoint(
            label = month.month.getDisplayName(TextStyle.SHORT, Locale.US),
            income = kotlin.math.floor(income * 100.0 + 0.5) / 100.0,
            expenses = kotlin.math.floor(expenses * 100.0 + 0.5) / 100.0,
        )
    }
}

class ContactsViewModel(private val repository: ContactsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot -> _uiState.update { it.copy(snapshot = snapshot, isLoading = false, error = null) } },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load contacts")
                    }
                },
            )
        }
    }

    fun onQuery(value: String) = _uiState.update { it.copy(query = value) }
    fun selectSort(value: String) = _uiState.update { it.copy(sort = value) }
    fun selectView(value: String) = _uiState.update { it.copy(view = value) }

    fun visibleContacts(): List<ScoredContact> {
        val state = _uiState.value
        val summaries = state.snapshot?.contacts ?: return emptyList()
        val scored = smartSearchContacts(summaries.map { it.contact }, state.query)
        val scores = scored.associate { it.contact.id to it.score }
        val balances = summaries.associate { it.contact.id to it.balance }
        val lastDates = summaries.associate { it.contact.id to it.activity.lastDate }
        val ordered = sortContacts(scored.map { it.contact }, state.sort, balances, lastDates)
        return ordered.map { ScoredContact(it, scores[it.id] ?: 0) }
    }

    fun detail(id: String): ContactActivity? =
        _uiState.value.snapshot?.contacts?.firstOrNull { it.contact.id == id }?.activity

    fun openCreate() = _uiState.update {
        it.copy(
            drawer = ContactDrawer.Form(null),
            name = "", type = "other", phone = "", email = "", address = "", notes = "",
            photoUrl = "", formError = null,
        )
    }

    fun openEdit(id: String) {
        val contact = _uiState.value.snapshot?.contacts?.firstOrNull { it.contact.id == id }?.contact ?: return
        _uiState.update {
            it.copy(
                drawer = ContactDrawer.Form(id),
                name = contact.name,
                type = contact.type,
                phone = contact.phone.orEmpty(),
                email = contact.email.orEmpty(),
                address = contact.address.orEmpty(),
                notes = contact.notes.orEmpty(),
                photoUrl = contact.photoUrl.orEmpty(),
                formError = null,
            )
        }
    }

    fun openDetail(id: String) = _uiState.update { it.copy(drawer = ContactDrawer.Detail(id)) }
    fun openDelete(id: String) = _uiState.update { it.copy(drawer = ContactDrawer.Delete(id)) }
    fun closeDrawer() = _uiState.update { it.copy(drawer = ContactDrawer.None, formError = null) }

    fun onName(value: String) = _uiState.update { it.copy(name = value, formError = null) }
    fun onType(value: String) = _uiState.update { it.copy(type = value) }
    fun onPhone(value: String) = _uiState.update { it.copy(phone = value) }
    fun onEmail(value: String) = _uiState.update { it.copy(email = value) }
    fun onAddress(value: String) = _uiState.update { it.copy(address = value) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value) }
    fun onPhotoUrl(value: String) = _uiState.update { it.copy(photoUrl = value) }
    fun onReason(value: String) = _uiState.update { it.copy(reason = value) }

    fun uploadPhoto(bytes: ByteArray, mime: String) {
        viewModelScope.launch {
            repository.uploadPhoto(bytes, mime).fold(
                onSuccess = { url -> _uiState.update { it.copy(photoUrl = url, formError = null) } },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(formError = failure.message ?: "Could not upload photo") }
                },
            )
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.name.isBlank()) {
            _uiState.update { it.copy(formError = "Name is required") }
            return
        }
        val input = ContactInput(
            name = state.name.trim(),
            type = state.type,
            phone = state.phone.takeIf { it.isNotBlank() },
            email = state.email.takeIf { it.isNotBlank() },
            address = state.address.takeIf { it.isNotBlank() },
            notes = state.notes.takeIf { it.isNotBlank() },
            photoUrl = state.photoUrl.takeIf { it.isNotBlank() },
        )
        val editing = (state.drawer as? ContactDrawer.Form)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = ContactDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not save contact") }
                },
            )
        }
    }

    fun delete(id: String, reason: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(id, reason.ifBlank { "Removed from contacts" }).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = ContactDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not delete contact") }
                },
            )
        }
    }
}
