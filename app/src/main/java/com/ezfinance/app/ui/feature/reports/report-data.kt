package com.ezfinance.app.ui.feature.reports

import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.isTransfer
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.matchesDate
import kotlinx.serialization.Serializable
import kotlin.math.floor

/** Unified Reports only: one four-tab surface, never a dedicated ledger report module. */
object ReportTabs {
    const val COMBINED = "combined"
    const val PERSONAL = "personal"
    const val LEDGER = "ledger"
    const val GROUPS = "groups"
    val ALL = listOf(COMBINED, PERSONAL, LEDGER, GROUPS)
}

@Serializable
data class ReportContactRow(val id: String, val name: String)

@Serializable
data class PersonalReportRow(
    val id: String,
    val date: String,
    val description: String,
    val category: String,
    val type: String,
    val amount: Double,
    val currency: String,
    val fxRateToUsd: Double? = null,
)

@Serializable
data class LedgerReportRow(
    val id: String,
    val date: String,
    val contact: String,
    val typeLabel: String,
    val description: String,
    val amount: Double,
    val currency: String,
    val fxRateToUsd: Double? = null,
)

@Serializable
data class GroupsReportRow(
    val id: String,
    val groupId: String = "",
    val groupName: String,
    val date: String,
    val expense: String,
    val splitRule: String,
    val amount: Double,
    val currency: String,
    val fxRateToUsd: Double? = null,
)

data class Convertible(
    val id: String,
    val amount: Double,
    val currency: String,
    val date: String,
    val fxRateToUsd: Double?,
)

@Serializable
data class ConvertedRow<T>(
    val row: T,
    val amount: Double?,
    val original: Double,
    val currency: String,
)

@Serializable
data class ConversionResult<T>(
    val items: List<ConvertedRow<T>>,
    val total: Double?,
    val unconverted: Int,
)

data class GroupsRowsResult(val rows: List<GroupsReportRow>, val settlements: Int)

@Serializable
data class CombinedRow(
    val key: String,
    val module: String,
    val records: Int,
    val detail: String,
    val total: Double?,
    val href: String,
    val linkLabel: String,
)

@Serializable
data class ReportsSnapshot(
    val personal: ConversionResult<PersonalReportRow>,
    val ledger: ConversionResult<LedgerReportRow>,
    val groups: ConversionResult<GroupsReportRow>,
    val combined: List<CombinedRow>,
    val unconverted: Int,
    val displayCurrency: String,
)

private fun roundCents(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

/** A non-positive snapshot is absence, never a silent 1:1 fallback. */
fun snapshotRate(value: Double?): Double? = value?.takeIf { it > 0.0 }

fun reportMoney(value: Double?, currency: String): String =
    if (value == null) "Unconverted" else money(currency, value)

private fun usdAmount(source: Convertible): Double? {
    if (source.currency == "USD") return source.amount
    val rate = snapshotRate(source.fxRateToUsd) ?: return null
    return source.amount * rate
}

private fun convert(source: Convertible, rates: List<ExchangeRateRow>, displayCurrency: String): Double? {
    if (source.currency == displayCurrency) return roundCents(source.amount)
    val usd = usdAmount(source) ?: return null
    if (displayCurrency == "USD") return roundCents(usd)
    val usdToDisplay = rates
        .filter { it.fromCurrency == "USD" && it.toCurrency == displayCurrency && it.asOf <= source.date }
        .maxByOrNull { it.asOf }?.rate
        ?: return null
    return roundCents(usd * usdToDisplay)
}

/** One null amount nulls the whole total; counts are never summed as money. */
fun <T> convertRows(
    items: List<T>,
    toConvertible: (T) -> Convertible,
    rates: List<ExchangeRateRow>,
    displayCurrency: String,
): ConversionResult<T> {
    val converted = items.map { row ->
        val source = toConvertible(row)
        ConvertedRow(row, convert(source, rates, displayCurrency), source.amount, source.currency)
    }
    val total = if (converted.any { it.amount == null }) null
    else roundCents(converted.sumOf { it.amount ?: 0.0 })
    return ConversionResult(converted, total, converted.count { it.amount == null })
}

fun personalRows(
    entries: List<TransactionRow>,
    categories: List<CategoryRow>,
    range: FilterRange,
): List<PersonalReportRow> {
    val names = categories.associate { it.id to it.name }
    return entries.filter {
        it.deletedAt == null && it.source == "personal" && !isTransfer(it) && matchesDate(it.date, range)
    }.map { row ->
        PersonalReportRow(
            id = row.id,
            date = row.date,
            description = row.description,
            category = names[row.categoryId] ?: "Uncategorized",
            type = if (row.direction == "in") "Income" else "Expense",
            amount = row.amount,
            currency = row.currency,
            fxRateToUsd = snapshotRate(row.fxRateToUsd),
        )
    }
}

fun ledgerRows(
    entries: List<TransactionRow>,
    contacts: List<ReportContactRow>,
    range: FilterRange,
): List<LedgerReportRow> {
    val names = contacts.associate { it.id to it.name }
    return entries.filter {
        it.deletedAt == null && it.source == "ledger" && matchesDate(it.date, range)
    }.map { row ->
        LedgerReportRow(
            id = row.id,
            date = row.date,
            contact = names[row.contactId] ?: "Unspecified",
            typeLabel = if (row.direction == "in") "You Gave" else "You Got",
            description = row.description,
            amount = row.amount,
            currency = row.currency,
            fxRateToUsd = snapshotRate(row.fxRateToUsd),
        )
    }
}

fun groupsRows(
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    settlements: List<SettlementRow>,
    range: FilterRange,
): GroupsRowsResult {
    val names = groups.associate { it.id to it.name }
    val rows = expenses.filter { it.deletedAt == null && matchesDate(it.date, range) }.map { row ->
        GroupsReportRow(
            id = row.id,
            groupId = row.groupId,
            groupName = names[row.groupId] ?: "Unknown group",
            date = row.date,
            expense = row.title,
            splitRule = row.splitRule,
            amount = row.amount,
            currency = row.currency,
            fxRateToUsd = snapshotRate(row.fxRateToUsd),
        )
    }
    return GroupsRowsResult(rows, settlements.count { matchesDate(it.date, range) })
}
