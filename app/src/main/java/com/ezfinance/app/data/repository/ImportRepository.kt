package com.ezfinance.app.data.repository

import java.time.LocalDate
import java.time.format.DateTimeParseException

private const val MAX_ROWS = 500
private const val MAX_BYTES = 5L * 1024 * 1024

data class CsvData(
    val headers: List<String>,
    val rows: List<Map<String, String>>,
    val delimiter: Char,
    val truncated: Boolean,
)

data class ImportCandidate(
    val date: String,
    val amount: Double,
    val type: String,
    val description: String,
    val accountId: String?,
    val categoryId: String?,
    val goalName: String?,
    val goalAmount: Double?,
)

data class PersonalPlanRow(
    val direction: String,
    val amount: Double,
    val createOnly: Boolean = true,
)

data class LedgerCandidate(
    val contactName: String,
    val gave: Double,
    val got: Double,
    val date: String,
    val description: String,
)

data class LedgerPlanRow(
    val direction: String,
    val amount: Double,
    val createOnly: Boolean = true,
)

/** One wizard state for both enabled sources; groups is display-only. */
data class ImportUiState(
    val step: Int = 1,
    val source: String = "personal",
    val rows: List<String> = emptyList(),
    val mapping: Map<String, Int> = emptyMap(),
    val disabledSource: String = "groups",
)

fun switchSource(state: ImportUiState, source: String): ImportUiState =
    if (source == "groups") state else state.copy(step = 1, source = source, rows = emptyList(), mapping = emptyMap())

fun validateCsvFile(name: String, size: Long): String? = when {
    !name.endsWith(".csv", ignoreCase = true) -> "Choose a .csv file"
    size > MAX_BYTES -> "CSV file is too large (5 MB maximum)"
    else -> null
}

/** RFC-4180 parser with BOM strip and comma/semicolon detection. */
fun parseCsv(text: String): CsvData {
    val source = text.removePrefix("\uFEFF")
    if (source.isEmpty()) return CsvData(emptyList(), emptyList(), ',', false)
    val firstLine = source.lineSequence().firstOrNull().orEmpty()
    val delimiter = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','

    val parsed = mutableListOf<List<String>>()
    val current = mutableListOf<String>()
    val cell = StringBuilder()
    var inQuotes = false
    var index = 0

    fun pushRow() {
        current.add(cell.toString().trim())
        val row = current.toList()
        if (row.any { it.isNotBlank() }) parsed.add(row)
        current.clear()
        cell.clear()
    }

    while (index < source.length) {
        val char = source[index]
        if (inQuotes) {
            when {
                char == '"' && index + 1 < source.length && source[index + 1] == '"' -> {
                    cell.append('"')
                    index += 2
                    continue
                }
                char == '"' -> {
                    inQuotes = false
                    index++
                    continue
                }
                else -> cell.append(char)
            }
            index++
            continue
        }
        when (char) {
            '"' -> {
                inQuotes = true
                index++
            }
            delimiter -> {
                current.add(cell.toString().trim())
                cell.clear()
                index++
            }
            '\r' -> {
                if (index + 1 < source.length && source[index + 1] == '\n') index++
                pushRow()
                index++
            }
            '\n' -> {
                pushRow()
                index++
            }
            else -> {
                cell.append(char)
                index++
            }
        }
    }
    if (cell.isNotEmpty() || current.isNotEmpty()) pushRow()

    val rawHeaders = parsed.firstOrNull() ?: emptyList()
    val seen = LinkedHashMap<String, Int>()
    val headers = rawHeaders.mapIndexed { position, raw ->
        val base = raw.ifBlank { "Column ${position + 1}" }
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base $count"
    }
    val rows = parsed.drop(1).map { cells ->
        headers.mapIndexed { position, header -> header to cells.getOrNull(position).orEmpty() }.toMap()
    }
    return CsvData(headers, rows.take(MAX_ROWS), delimiter, rows.size > MAX_ROWS)
}

private val PERSONAL_ALIASES = mapOf(
    "date" to listOf("date", "transaction date", "transaction_date", "posted date"),
    "account_id" to listOf("account", "account_id", "account name", "wallet"),
    "type" to listOf("type", "direction", "kind"),
    "category" to listOf("category", "category name"),
    "amount" to listOf("amount", "value", "total"),
    "description" to listOf("description", "title", "particulars", "details", "memo"),
    "notes" to listOf("notes", "note"),
    "goal_name" to listOf("goal", "goal_name", "goal title"),
    "frequency" to listOf("frequency", "recurring", "repeat", "interval"),
)

private val LEDGER_ALIASES = mapOf(
    "contact_name" to listOf("contact", "contact_name", "name", "person"),
    "you_give" to listOf("you_give", "you give", "you gave", "gave", "give", "debit"),
    "you_got" to listOf("you_got", "you got", "got", "receive", "credit"),
    "date" to listOf("date"),
    "description" to listOf("description", "title", "particulars"),
    "notes" to listOf("notes", "note"),
)

private fun normalized(value: String) = value.trim().lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

fun autoMapHeaders(headers: List<String>, source: String): Map<String, Int> {
    val aliases = if (source == "ledger") LEDGER_ALIASES else PERSONAL_ALIASES
    val used = mutableSetOf<Int>()
    val result = LinkedHashMap<String, Int>()
    aliases.forEach { (field, names) ->
        val match = headers.indices.firstOrNull { index ->
            index !in used && normalized(headers[index]) in names.map { alias -> normalized(alias) }
        } ?: -1
        if (match >= 0) {
            result[field] = match
            used.add(match)
        }
    }
    return result
}

fun validateMapping(mapping: Map<String, Int>, source: String): String? {
    if (mapping.isEmpty()) return "Map at least one column."
    if (mapping.values.toSet().size != mapping.size) return "Each field can be mapped to only one column."
    val required = if (source == "ledger") listOf("contact_name", "date", "you_give")
    else listOf("date", "type", "amount")
    if (required.any { it !in mapping }) return "${required.first { it !in mapping }} is required.".replaceFirstChar { it.uppercase() }
    return null
}

private val DATE_FORMATS = listOf("yyyy-MM-dd", "yyyy/MM/dd", "yyyyMMdd", "dd-MM-yyyy", "dd/MM/yyyy", "ddMMyyyy")

/**
 * Audit M4: ambiguous numeric dates (04/05/2026) follow the wizard's explicit
 * date-order choice instead of silently assuming day-first. ISO forms unaffected.
 */
fun normalizeDate(value: String, today: String, preferMonthFirst: Boolean = false): String? {
    val trimmed = value.trim()
    val pattern = when {
        trimmed.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> "yyyy-MM-dd"
        trimmed.matches(Regex("\\d{4}/\\d{2}/\\d{2}")) -> "yyyy/MM/dd"
        trimmed.length == 8 && trimmed.all { it.isDigit() } -> "yyyyMMdd"
        trimmed.contains('/') -> if (preferMonthFirst) "MM/dd/yyyy" else "dd/MM/yyyy"
        else -> if (preferMonthFirst) "MM-dd-yyyy" else "dd-MM-yyyy"
    }
    val formatter = java.time.format.DateTimeFormatter.ofPattern(pattern)
    val parsed = try {
        LocalDate.parse(trimmed, formatter)
    } catch (error: DateTimeParseException) {
        null
    } ?: return null
    if (parsed.format(formatter) != trimmed) return null
    if (parsed.toString().length != 10) return null
    if (parsed.toString() > today) return null
    return parsed.toString()
}

fun parseAmount(value: String): Double? {
    val cleaned = value.replace("\u00A0", "").replace(" ", "").replace(",", "")
        .dropWhile { !it.isDigit() && it != '+' && it != '-' }
    if (!Regex("^\\+?\\d+(?:\\.\\d{1,2})?$").matches(cleaned)) return null
    val amount = cleaned.toDoubleOrNull() ?: return null
    return if (amount > 0) amount else null
}

fun normalizeType(value: String): String = when (value.trim().lowercase()) {
    "income", "credit", "in" -> "income"
    "expense", "debit", "out" -> "expense"
    else -> if (value.contains("transfer", ignoreCase = true)) "transfer" else value.trim().lowercase()
}

fun buildPersonalPlan(candidates: List<ImportCandidate>): List<PersonalPlanRow> =
    candidates.map { PersonalPlanRow(it.type, it.amount) }

fun buildLedgerPlan(
    candidates: List<LedgerCandidate>,
    contacts: Map<String, String>,
    today: String,
    preferMonthFirst: Boolean = false,
): List<LedgerPlanRow> = candidates.mapNotNull { candidate ->
    if (candidate.contactName.trim().lowercase() !in contacts) return@mapNotNull null
    if (normalizeDate(candidate.date, today, preferMonthFirst) == null) return@mapNotNull null
    if (candidate.gave < 0 || candidate.got < 0 || (candidate.gave > 0 && candidate.got > 0)) return@mapNotNull null
    val amount = if (candidate.gave > 0) candidate.gave else candidate.got
    if (amount <= 0) return@mapNotNull null
    LedgerPlanRow(if (candidate.gave > 0) "in" else "out", amount)
}
