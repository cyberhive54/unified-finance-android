package com.ezfinance.app.ui.feature.bills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.BillInput
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.validateBill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URL

sealed interface BillDrawer {
    data object None : BillDrawer
    data object Form : BillDrawer
    data class View(val id: String) : BillDrawer
    data class Delete(val id: String) : BillDrawer
}

data class BillsUiState(
    val bills: List<BillRow> = emptyList(),
    val contactNames: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val drawer: BillDrawer = BillDrawer.None,
    val imageUrl: String = "",
    val billNumber: String = "",
    val billDate: String = "",
    val amount: String = "",
    val contactId: String = "",
    val ledgerEntryId: String = "",
    val notes: String = "",
    val reason: String = "",
    val formError: String? = null,
    val isSaving: Boolean = false,
)

/** Only signed Cloudinary HTTPS URLs may reach the viewer. */
fun safeViewerUrl(url: String): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    return runCatching {
        val host = URL(url).host
        host == "res.cloudinary.com" || host.endsWith(".cloudinary.com")
    }.getOrDefault(false)
}

fun validateBillForm(state: BillsUiState): String? {
    val amount = state.amount.toDoubleOrNull() ?: return "Amount must be a number"
    val message = validateBill(
        BillInput(
            imageUrl = state.imageUrl,
            billNumber = state.billNumber.takeIf { it.isNotBlank() },
            billDate = state.billDate.takeIf { it.isNotBlank() },
            billAmount = amount,
            contactId = state.contactId.takeIf { it.isNotBlank() },
            ledgerEntryId = state.ledgerEntryId.takeIf { it.isNotBlank() },
            notes = state.notes.takeIf { it.isNotBlank() },
        ),
    )
    return message
}

fun billRow(number: String?, date: String?, amount: String?, contact: String?): Pair<String, String> =
    "${number ?: "—"} · ${date ?: "—"}" to "${amount ?: "—"} · ${contact ?: "—"}"

class BillsViewModel(
    private val repository: BillsRepository,
    private val contactsRepository: ContactsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BillsUiState())
    val uiState: StateFlow<BillsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { bills ->
                    val names = runCatching { contactsRepository.load().getOrThrow().contacts.associate { it.contact.id to it.contact.name } }
                        .getOrDefault(emptyMap())
                    _uiState.update { it.copy(bills = bills, contactNames = names, isLoading = false, error = null) }
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load bills")
                    }
                },
            )
        }
    }

    fun openCreate() = _uiState.update {
        it.copy(
            drawer = BillDrawer.Form,
            imageUrl = "", billNumber = "", billDate = "", amount = "", contactId = "",
            ledgerEntryId = "", notes = "", formError = null,
        )
    }
    /** Scan prefill: opens the create drawer with parsed fields; uploads the image when provided. */
    fun openPrefilled(amount: String, date: String, notes: String, imageBytes: ByteArray? = null, mime: String = "image/jpeg") {
        openCreate()
        _uiState.update { it.copy(amount = amount, billDate = date, notes = notes) }
        if (imageBytes != null) uploadImage(imageBytes, mime)
    }

    fun openView(id: String) = _uiState.update { it.copy(drawer = BillDrawer.View(id)) }
    fun openDelete(id: String) = _uiState.update { it.copy(drawer = BillDrawer.Delete(id), reason = "") }
    fun closeDrawer() = _uiState.update { it.copy(drawer = BillDrawer.None, formError = null) }

    fun onBillNumber(value: String) = _uiState.update { it.copy(billNumber = value) }
    fun onBillDate(value: String) = _uiState.update { it.copy(billDate = value, formError = null) }
    fun onAmount(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onContactId(value: String) = _uiState.update { it.copy(contactId = value) }
    fun onLedgerEntryId(value: String) = _uiState.update { it.copy(ledgerEntryId = value) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value) }
    fun onReason(value: String) = _uiState.update { it.copy(reason = value) }

    fun uploadImage(bytes: ByteArray, mime: String) {
        viewModelScope.launch {
            repository.uploadImage(bytes, mime).fold(
                onSuccess = { upload -> _uiState.update { it.copy(imageUrl = upload.url, formError = null) } },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(formError = failure.message ?: "Could not upload image") }
                },
            )
        }
    }

    fun create() {
        val state = _uiState.value
        val message = validateBillForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = BillInput(
            imageUrl = state.imageUrl,
            billNumber = state.billNumber.takeIf { it.isNotBlank() },
            billDate = state.billDate.takeIf { it.isNotBlank() },
            billAmount = state.amount.toDoubleOrNull(),
            contactId = state.contactId.takeIf { it.isNotBlank() },
            ledgerEntryId = state.ledgerEntryId.takeIf { it.isNotBlank() },
            notes = state.notes.takeIf { it.isNotBlank() },
        )
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.create(input).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = BillDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not save bill") }
                },
            )
        }
    }

    fun delete(id: String, reason: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(id, reason.ifBlank { "Deleted from bills" }).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = BillDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not delete bill") }
                },
            )
        }
    }
}
