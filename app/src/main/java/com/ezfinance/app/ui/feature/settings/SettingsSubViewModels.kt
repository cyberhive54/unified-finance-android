package com.ezfinance.app.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.repository.ExchangeRatesRepository
import com.ezfinance.app.data.repository.ProfileRepository
import com.ezfinance.app.data.repository.TaxonomyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Profile (step 35) -----------------------------------------------------

data class ProfileUiState(
    val profile: ProfileRow? = null,
    val name: String = "",
    val email: String = "",
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class ProfileViewModel(
    private val repository: ProfileRepository,
    private val emailProvider: () -> String = { "" },
    /** False when this build has no attachments signer configured (local.properties / CI secrets). */
    private val signerConfigured: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { profile ->
                    _uiState.update {
                        it.copy(
                            profile = profile,
                            name = profile.fullName,
                            email = emailProvider(),
                            isLoading = false,
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isLoading = false, error = error.message ?: "Your profile could not be loaded.") }
                },
            )
        }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, error = null) }

    fun save() {
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            repository.saveName(_uiState.value.name).fold(
                onSuccess = { profile ->
                    _uiState.update {
                        it.copy(profile = profile, name = profile.fullName, isSaving = false, message = "Saved.")
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isSaving = false, error = error.message ?: "Your profile could not be saved.")
                    }
                },
            )
        }
    }

    fun uploadPhoto(bytes: ByteArray, mime: String) {
        // Pre-flight so a misconfigured build explains itself instead of failing
        // deep inside the signer bridge with a raw HTTPS/allowlist message.
        val preflight = when {
            !signerConfigured -> "Photo upload isn't set up in this build yet (no signer URL configured), so your photo was not changed."
            mime !in setOf("image/jpeg", "image/png", "image/webp") ->
                "Use a JPEG, PNG or WebP image."
            bytes.isEmpty() -> "That image could not be read. Try choosing it again."
            bytes.size > PROFILE_PHOTO_MAX_BYTES ->
                "That photo is larger than 3 MB. Choose a smaller image."
            else -> null
        }
        if (preflight != null) {
            _uiState.update { it.copy(error = preflight, message = null) }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            repository.uploadPhoto(bytes, mime).fold(
                onSuccess = { profile ->
                    _uiState.update { it.copy(profile = profile, isSaving = false, message = "Photo updated.") }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isSaving = false, error = friendlyPhotoError(error))
                    }
                },
            )
        }
    }

    fun removePhoto() {
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            repository.removePhoto().fold(
                onSuccess = { profile ->
                    _uiState.update { it.copy(profile = profile, isSaving = false, message = "Photo removed.") }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isSaving = false, error = error.message ?: "The photo could not be removed.")
                    }
                },
            )
        }
    }
}

const val PROFILE_PHOTO_MAX_BYTES = 3 * 1024 * 1024

/** Maps signer/upload failures to copy that names the actual problem. */
fun friendlyPhotoError(error: Throwable): String {
    val raw = error.message.orEmpty()
    return when {
        "signer" in raw.lowercase() || "allowlist" in raw.lowercase() ||
            "https" in raw.lowercase() || "not configured" in raw.lowercase() ->
            "Photo upload isn't set up in this build yet (signer not configured), so your photo was not changed."
        "only jpeg" in raw.lowercase() -> "Use a JPEG, PNG or WebP image."
        "image must be between" in raw.lowercase() -> "That photo is larger than 3 MB. Choose a smaller image."
        raw.isNotBlank() -> raw
        else -> "The photo could not be uploaded. Try again."
    }
}

// --- Categories & priorities (step 35) --------------------------------------

data class TaxonomyUiState(
    val kind: String = "expense",
    val expenseCategories: List<CategoryRow> = emptyList(),
    val incomeCategories: List<CategoryRow> = emptyList(),
    val priorities: List<PriorityRow> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val message: String? = null,
) {
    val visibleCategories: List<CategoryRow>
        get() = if (kind == "income") incomeCategories else expenseCategories
}

class TaxonomyViewModel(
    private val repository: TaxonomyRepository = TaxonomyRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaxonomyUiState())
    val uiState: StateFlow<TaxonomyUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            val expense = repository.loadCategories("expense")
            val income = repository.loadCategories("income")
            val priorities = repository.loadPriorities()
            val failure = expense.exceptionOrNull() ?: income.exceptionOrNull() ?: priorities.exceptionOrNull()
            _uiState.update {
                it.copy(
                    expenseCategories = expense.getOrDefault(emptyList()),
                    incomeCategories = income.getOrDefault(emptyList()),
                    priorities = priorities.getOrDefault(emptyList()),
                    isLoading = false,
                    error = failure?.message,
                )
            }
        }
    }

    fun setKind(kind: String) = _uiState.update { it.copy(kind = kind) }

    fun addCategory(name: String) = mutate { repository.addCategory(name, _uiState.value.kind) }
    fun renameCategory(id: String, name: String) = mutate { repository.renameCategory(id, name) }
    fun deleteCategory(id: String) = mutate { repository.deleteCategory(id) }

    fun addPriority(name: String) = mutate { repository.addPriority(name) }
    fun renamePriority(id: String, name: String) = mutate { repository.renamePriority(id, name) }
    fun deletePriority(id: String) = mutate { repository.deletePriority(id) }

    private fun <T> mutate(block: suspend () -> Result<T>) {
        viewModelScope.launch {
            block().fold(
                onSuccess = {
                    _uiState.update { it.copy(error = null) }
                    reload()
                },
                onFailure = { error ->
                    _uiState.update { it.copy(error = error.message ?: "Could not save. Try again.") }
                },
            )
        }
    }
}

// --- Exchange rates (step 35) ------------------------------------------------

data class ExchangeUiState(
    val rates: List<ExchangeRateRow> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSaving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class ExchangeViewModel(
    private val repository: ExchangeRatesRepository = ExchangeRatesRepository(),
    private val defaultCurrencyProvider: () -> String = { "USD" },
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExchangeUiState())
    val uiState: StateFlow<ExchangeUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { rates -> _uiState.update { it.copy(rates = rates, isLoading = false, error = null) } },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isLoading = false, error = error.message ?: "Exchange rates could not be loaded.")
                    }
                },
            )
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, error = null, message = null) }
        viewModelScope.launch {
            repository.refreshDaily(defaultCurrencyProvider()).fold(
                onSuccess = { count ->
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            message = if (count == 0) "No new rates were available." else "Refreshed $count rates.",
                        )
                    }
                    reload()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isRefreshing = false, error = error.message ?: "Rates could not be refreshed.")
                    }
                },
            )
        }
    }

    fun saveManual(from: String, to: String, date: String, rate: Double) {
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            repository.saveManual(from, to, date, rate).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, message = "Manual rate saved.") }
                    reload()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isSaving = false, error = error.message ?: "The rate could not be saved.")
                    }
                },
            )
        }
    }
}
