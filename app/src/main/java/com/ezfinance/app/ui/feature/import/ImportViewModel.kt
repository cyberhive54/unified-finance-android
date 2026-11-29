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
    val today: String = LocalDate.now().toString(),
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
        state.copy(step = reset.step, source = reset.source, mapping = emptyMap(), selected = emptySet(), csv = null, error = null, message = null)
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

    fun import() {
        val state = _uiState.value
        val csv = state.csv ?: return
        if (state.accountId.isBlank()) {
            _uiState.update { it.copy(error = "Choose the destination account or contact") }
            return
        }
        _uiState.update { it.copy(isImporting = true, error = null) }
        viewModelScope.launch {
            val result = if (state.source == "ledger") {
                importLedgerRows(state, csv)
            } else {
                importPersonalRows(state, csv)
            }
            result.fold(
                onSuccess = { count ->
                    _uiState.update { it.copy(isImporting = false, message = "Created $count rows", step = 3) }
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isImporting = false, error = failure.message ?: "Import failed") }
                },
            )
        }
    }

    private fun candidates(state: ImportScreenState, csv: CsvData): List<ImportCandidate> {
        val mapping = state.mapping
        return csv.rows.filterIndexed { index, _ -> index in state.selected }.mapNotNull { row ->
            val date = mapping["date"]?.let { row[csv.headers[it]] }?.let { normalizeDate(it, state.today) } ?: return@mapNotNull null
            val amount = mapping["amount"]?.let { row[csv.headers[it]] }?.let { parseAmount(it) } ?: return@mapNotNull null
            val description = mapping["description"]?.let { row[csv.headers[it]] }.orEmpty()
            val type = mapping["type"]?.let { row[csv.headers[it]] }?.let { normalizeType(it) } ?: "expense"
            ImportCandidate(date, amount, type, description, state.accountId, null, null, null)
        }
    }

    private suspend fun importPersonalRows(state: ImportScreenState, csv: CsvData): Result<Int> = runCatching {
        var created = 0
        for (candidate in candidates(state, csv)) {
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
        }
        created
    }

    private suspend fun importLedgerRows(state: ImportScreenState, csv: CsvData): Result<Int> = runCatching {
        val contacts = ledgerRepository.load().getOrThrow().contacts.associate { it.name.lowercase() to it.id }
        val rows = csv.rows.filterIndexed { index, _ -> index in state.selected }.mapNotNull { row ->
            val date = mappingDate(state, csv, row) ?: return@mapNotNull null
            val gave = mappingAmount(state, csv, row, "you_give")
            val got = mappingAmount(state, csv, row, "you_got")
            LedgerCandidate(state.accountId, gave, got, date, mappingText(state, csv, row, "description"))
        }
        val plans: List<LedgerPlanRow> = buildLedgerPlan(rows, contacts, state.today)
        rows.zip(plans).forEach { (row, plan) ->
            ledgerRepository.create(
                com.ezfinance.app.data.repository.LedgerInput(
                    amount = plan.amount,
                    direction = plan.direction,
                    contactId = contacts[row.contactName.trim().lowercase()],
                    date = row.date,
                    description = row.description.ifBlank { "Imported ledger entry" },
                ),
            ).getOrThrow()
        }
        plans.size
    }

    private fun mappingDate(state: ImportScreenState, csv: CsvData, row: Map<String, String>): String? {
        val key = csv.headers.getOrNull(state.mapping["date"] ?: -1) ?: return null
        return row[key]?.let { normalizeDate(it, state.today) }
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
