package com.ezfinance.app.ui.feature.import

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.CsvData
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.ImportUiState
import com.ezfinance.app.data.repository.LedgerCandidate
import com.ezfinance.app.data.repository.LedgerPlanRow
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.autoMapHeaders
import com.ezfinance.app.data.repository.buildLedgerPlan
import com.ezfinance.app.data.repository.normalizeDate
import com.ezfinance.app.data.repository.normalizeType
import com.ezfinance.app.data.repository.parseAmount
import com.ezfinance.app.data.repository.parseCsv
import com.ezfinance.app.data.repository.switchSource
import com.ezfinance.app.data.repository.validateCsvFile
import com.ezfinance.app.data.repository.validateMapping
import com.ezfinance.app.data.repository.ImportCandidate
import com.ezfinance.app.data.repository.PersonalPlanRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ImportScreenState(
    val step: Int = 1,
    val source: String = "personal",
    val csv: CsvData? = null,
    val mapping: Map<String, Int> = emptyMap(),
    val selected: Set<Int> = emptySet(),
    val accountId: String = "",
    val error: String? = null,
    val message: String? = null,
    val isImporting: Boolean = false,
    val fileName: String? = null,
    val importTotal: Int = 0,
    val importDone: Int = 0,
    val importSkipped: Int = 0,
    val importCreated: Int? = null,
    val today: String = LocalDate.now().toString(),
    /** Audit M4: wizard date-order choice (false = DD/MM, true = MM/DD). */
    val monthFirstDates: Boolean = false,
)

/** One wizard for both enabled sources; groups is disabled and never imported. */
class ImportViewModel(
    private val transactionsRepository: TransactionsRepository,
    private val ledgerRepository: LedgerRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportScreenState())
    val uiState: StateFlow<ImportScreenState> = _uiState.asStateFlow()

    fun switchSource(source: String) = _uiState.update { state ->
        val reset = switchSource(ImportUiState(state.step, state.source), source)
        state.copy(step = reset.step, source = reset.source, mapping = emptyMap(), selected = emptySet(), csv = null, error = null, message = null, fileName = null, importCreated = null)
    }

    fun onFileError(message: String) = _uiState.update { it.copy(error = message) }

    fun onCsv(text: String, name: String = "import.csv", size: Long = text.toByteArray().size.toLong()) {
        val fileError = validateCsvFile(name, size)
        if (fileError != null) {
            _uiState.update { it.copy(error = fileError) }
            return
        }
        val data = parseCsv(text)
        if (data.headers.isEmpty() || data.rows.isEmpty()) {
            _uiState.update { it.copy(error = "CSV has no headers or rows") }
            return
        }
        _uiState.update {
            it.copy(
                fileName = name,
                csv = data,
                mapping = autoMapHeaders(data.headers, it.source),
                selected = data.rows.indices.toSet(),
                step = 2,
                error = null,
            )
        }
    }

    fun onMapping(field: String, column: Int) = _uiState.update {
        it.copy(mapping = it.mapping + (field to column))
    }

    /** Audit M4: explicit DD/MM vs MM/DD choice for ambiguous numeric dates. */
    fun onDateOrder(monthFirst: Boolean) = _uiState.update { it.copy(monthFirstDates = monthFirst) }

    fun nextStep() {
        val state = _uiState.value
        if (state.step == 2) {
            val message = validateMapping(state.mapping, state.source)
            if (message != null) {
                _uiState.update { it.copy(error = message) }
                return
            }
        }
        _uiState.update { it.copy(step = (it.step + 1).coerceAtMost(3), error = null) }
    }

    fun previousStep() = _uiState.update { it.copy(step = (it.step - 1).coerceAtLeast(1), error = null) }
    fun toggleRow(index: Int) = _uiState.update {
        it.copy(selected = if (index in it.selected) it.selected - index else it.selected + index)
    }
    fun onAccountId(value: String) = _uiState.update { it.copy(accountId = value) }

    private var importJob: Job? = null

    fun import() {
        val state = _uiState.value
        val csv = state.csv ?: return
        if (state.accountId.isBlank()) {
            _uiState.update { it.copy(error = "Choose the destination account or contact") }
            return
        }
        val personalCandidates = if (state.source == "ledger") emptyList() else candidates(state, csv)
        importJob?.cancel()
        importJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImporting = true,
                    error = null,
                    importCreated = null,
                    importDone = 0,
                    importTotal = personalCandidates.size,
                    importSkipped = if (state.source == "ledger") 0 else state.selected.size - personalCandidates.size,
                )
            }
            try {
                val count = if (state.source == "ledger") {
                    importLedgerRows(state, csv)
                } else {
                    importPersonalRows(state, csv, personalCandidates)
                }
                _uiState.update { it.copy(isImporting = false, importCreated = count, message = "Created $count rows", step = 3) }
            } catch (error: CancellationException) {
                // Cancelled from the progress sheet: rows already inserted stay
                // inserted (stated in the sheet copy); back to the review step.
                _uiState.update { it.copy(isImporting = false) }
            } catch (error: Exception) {
                _uiState.update { it.copy(isImporting = false, error = error.message ?: "Import failed") }
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
    }

    fun dismissImportSuccess() = _uiState.update {
        it.copy(
            importCreated = null,
            step = 1,
            csv = null,
            mapping = emptyMap(),
            selected = emptySet(),
            message = null,
            importDone = 0,
            importTotal = 0,
            fileName = null,
        )
    }

    private fun candidates(state: ImportScreenState, csv: CsvData): List<ImportCandidate> {
        val mapping = state.mapping
        return csv.rows.filterIndexed { index, _ -> index in state.selected }.mapNotNull { row ->
            val date = mapping["date"]?.let { row[csv.headers[it]] }?.let { normalizeDate(it, state.today, state.monthFirstDates) } ?: return@mapNotNull null
            val amount = mapping["amount"]?.let { row[csv.headers[it]] }?.let { parseAmount(it) } ?: return@mapNotNull null
            val description = mapping["description"]?.let { row[csv.headers[it]] }.orEmpty()
            val type = mapping["type"]?.let { row[csv.headers[it]] }?.let { normalizeType(it) } ?: "expense"
            ImportCandidate(date, amount, type, description, state.accountId, null, null, null)
        }
    }

    private suspend fun importPersonalRows(
        state: ImportScreenState,
        csv: CsvData,
        candidates: List<ImportCandidate>,
    ): Int {
        var created = 0
        for (candidate in candidates) {
            currentCoroutineContext().ensureActive()
            transactionsRepository.create(
                com.ezfinance.app.data.repository.TransactionInput(
                    description = candidate.description.ifBlank { "Imported transaction" },
                    amount = candidate.amount,
                    direction = if (candidate.type == "income") "in" else "out",
                    date = candidate.date,
                    accountId = state.accountId,
                    categoryId = null,
                ),
            ).getOrThrow()
            created++
            _uiState.update { it.copy(importDone = created) }
        }
        return created
    }

    private suspend fun importLedgerRows(state: ImportScreenState, csv: CsvData): Int {
        val contacts = ledgerRepository.load().getOrThrow().contacts.associate { it.name.lowercase() to it.id }
        val rows = csv.rows.filterIndexed { index, _ -> index in state.selected }.mapNotNull { row ->
            val date = mappingDate(state, csv, row) ?: return@mapNotNull null
            val gave = mappingAmount(state, csv, row, "you_give")
            val got = mappingAmount(state, csv, row, "you_got")
            LedgerCandidate(state.accountId, gave, got, date, mappingText(state, csv, row, "description"))
        }
        val plans: List<LedgerPlanRow> = buildLedgerPlan(rows, contacts, state.today, state.monthFirstDates)
        _uiState.update { it.copy(importTotal = plans.size, importSkipped = state.selected.size - plans.size) }
        var created = 0
        rows.zip(plans).forEach { (row, plan) ->
            currentCoroutineContext().ensureActive()
            ledgerRepository.create(
                com.ezfinance.app.data.repository.LedgerInput(
                    amount = plan.amount,
                    direction = plan.direction,
                    contactId = contacts[row.contactName.trim().lowercase()],
                    date = row.date,
                    description = row.description.ifBlank { "Imported ledger entry" },
                ),
            ).getOrThrow()
            created++
            _uiState.update { it.copy(importDone = created) }
        }
        return created
    }

    private fun mappingDate(state: ImportScreenState, csv: CsvData, row: Map<String, String>): String? {
        val key = csv.headers.getOrNull(state.mapping["date"] ?: -1) ?: return null
        return row[key]?.let { normalizeDate(it, state.today, state.monthFirstDates) }
    }

    private fun mappingAmount(state: ImportScreenState, csv: CsvData, row: Map<String, String>, field: String): Double {
        val key = csv.headers.getOrNull(state.mapping[field] ?: -1) ?: return 0.0
        return row[key]?.let { parseAmount(it) } ?: 0.0
    }

    private fun mappingText(state: ImportScreenState, csv: CsvData, row: Map<String, String>, field: String): String {
        val key = csv.headers.getOrNull(state.mapping[field] ?: -1) ?: return ""
        return row[key] ?: ""
    }
}
