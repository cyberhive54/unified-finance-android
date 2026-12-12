package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import com.ezfinance.app.domain.BalanceEngine
import kotlinx.serialization.Serializable
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.floor

data class MonthlyPoint(
    val month: String,
    val prefix: String,
    val income: Double,
    val expenses: Double,
)

data class Bucket(val name: String, val value: Double)

data class AnalyticsResult(
    val monthly: List<MonthlyPoint>,
    val byCategory: List<Bucket>,
    val byAccount: List<Bucket>,
    val transfers: Int,
    val availableYears: List<Int> = emptyList(),
    val unconverted: Int = 0,
)

/**
 * Semantic palette roles, not colors: the UI resolves each name against the
 * current Material scheme so AMOLED/theme changes repaint every chart at once.
 */
object AnalyticsTokens {
    const val INCOME = "accent"
    const val EXPENSES = "chartSecondary"
    const val ACCOUNT_BAR = "chartSecondary"
    const val GRID = "border"
    const val AXIS = "textMuted"
    val ORDER = listOf("accent", "chartSecondary", "success", "warning", "destructive", "accentStrong", "textMuted")
}

private fun roundCents(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

fun isTransfer(entry: TransactionRow): Boolean =
    entry.transferPairId != null || (entry.metadata["transfer"] as? JsonPrimitive)?.booleanOrNull == true

/** Missing or non-positive snapshots are absence, never a 1:1 guess. */
private fun usdValue(entry: TransactionRow): Double? {
    if (entry.currency == "USD") return entry.amount
    val rate = entry.fxRateToUsd.takeIf { it > 0.0 } ?: return null
    return entry.amount * rate
}

private fun emptyMonth(anchor: LocalDate, offset: Int): MonthlyPoint {
    val month = anchor.withDayOfMonth(1).minusMonths(offset.toLong())
    return MonthlyPoint(
        month = month.month.getDisplayName(TextStyle.SHORT, Locale.US),
        prefix = month.toString().take(7),
        income = 0.0,
        expenses = 0.0,
    )
}

/** Web parity: six months ending at the anchor; buckets use only the anchor month. */
fun buildAnalytics(
    entries: List<TransactionRow>,
    categories: List<CategoryRow> = emptyList(),
    accounts: List<AccountRow> = emptyList(),
    anchor: LocalDate,
): AnalyticsResult {
    val valid = entries.filter { it.deletedAt == null && it.source == "personal" }
    val monthly = (5 downTo 0).map { offset -> emptyMonth(anchor, offset) }.toMutableList()

    for (entry in valid) {
        if (isTransfer(entry)) continue
        val prefix = entry.date.take(7)
        val point = monthly.firstOrNull { it.prefix == prefix } ?: continue
        val value = usdValue(entry) ?: continue
        val index = monthly.indexOf(point)
        monthly[index] = if (entry.direction == "in") {
            point.copy(income = point.income + value)
        } else {
            point.copy(expenses = point.expenses + value)
        }
    }
    val rounded = monthly.map { it.copy(income = roundCents(it.income), expenses = roundCents(it.expenses)) }

    val anchorPrefix = anchor.withDayOfMonth(1).toString().take(7)
    val anchorMonthOut = valid.filter {
        it.date.startsWith(anchorPrefix) && it.direction == "out" && !isTransfer(it)
    }
    val categoryNames = categories.associate { it.id to it.name }
    val accountNames = accounts.associate { it.id to it.name }

    fun sumBy(nameFor: (TransactionRow) -> String): List<Bucket> {
        val totals = LinkedHashMap<String, Double>()
        for (entry in anchorMonthOut) {
            val value = usdValue(entry) ?: continue
            val name = nameFor(entry)
            totals[name] = (totals[name] ?: 0.0) + value
        }
        return totals.map { (name, total) -> Bucket(name, roundCents(total)) }.sortedByDescending { it.value }
    }

    return AnalyticsResult(
        monthly = rounded,
        byCategory = sumBy { categoryNames[it.categoryId] ?: "Uncategorized" },
        byAccount = sumBy { accountNames[it.accountId] ?: "Unspecified" },
        transfers = valid.count(::isTransfer),
        availableYears = valid.mapNotNull { it.date.take(4).toIntOrNull() }.filter { it > 0 }.distinct().sorted(),
        unconverted = valid.count { !isTransfer(it) && usdValue(it) == null },
    )
}

/** Web presentation math: null baseline is absence, not +100%; denominator is absolute. */
fun analyticsPercentChange(current: Double, previous: Double?): Double? {
    if (previous == null || previous == 0.0) return null
    val change = ((current - previous) / kotlin.math.abs(previous)) * 100.0
    return if (change.isNaN() || change.isInfinite()) null else change
}

/** Category chart slices: top six plus a positive remainder bucket. */
fun categorySlices(rows: List<Bucket>): List<Bucket> {
    val top = rows.take(6)
    val other = rows.drop(6).sumOf { it.value }
    return if (other > 0) top + Bucket("Other", roundCents(other)) else top
}

@Serializable
data class WeekBucket(
    val index: Int,
    val startDay: Int,
    val endDay: Int,
    val incomeUsd: Double,
    val expensesUsd: Double,
)

@Serializable
data class CategorySpend(
    val categoryId: String?,
    val name: String,
    val amountUsd: Double,
    val count: Int,
)

/** Compact cross-module analytics (step 36): USD-based internals; the UI
 *  multiplies by [displayRate] to render in [displayCurrency]. */
@Serializable
data class AnalyticsCompactResult(
    val month: String,
    val incomeUsd: Double,
    val expensesUsd: Double,
    val savingsRate: Double,
    val dIncome: Double?,
    val dExpenses: Double?,
    val dSavingsRatePp: Double?,
    val weeks: List<WeekBucket>,
    val avgSpendPerDayUsd: Double,
    val categories: List<CategorySpend>,
    val ledgerGaveUsd: Double,
    val ledgerGotUsd: Double,
    val owedUsd: Double,
    val oweUsd: Double,
    val groupShareUsd: Double,
    val groupSettlementsNetUsd: Double,
    val unconverted: Int,
    val transfers: Int,
    val displayCurrency: String,
    val displayRate: Double,
)

/**
 * Compact builder (step 36): personal in/out + weekly buckets + category
 * counts, ledger gave/got + outstanding, groups share/settlements — all in
 * USD via stored snapshots or the latest cached rates, never a guessed 1:1
 * (unconverted rows are excluded and counted).
 */
fun buildCompactAnalytics(
    personal: List<TransactionRow>,
    ledger: List<TransactionRow>,
    categories: List<CategoryRow>,
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    shares: List<SplitShareRow>,
    settlements: List<SettlementRow>,
    rates: List<ExchangeRateRow>,
    userId: String,
    month: YearMonth,
    today: LocalDate,
    displayCurrency: String,
): AnalyticsCompactResult {
    val latestRate = LinkedHashMap<String, Double>()
    for (row in rates.sortedByDescending { it.asOf }) {
        val key = "${row.fromCurrency}->${row.toCurrency}"
        if (key !in latestRate) latestRate[key] = row.rate
    }
    fun usdOf(amount: Double, currency: String, entryFx: Double?): Double? = when {
        currency == "USD" -> amount
        entryFx != null && entryFx > 0 -> amount * entryFx
        else -> latestRate["USD->$currency"]?.let { amount / it }
    }
    val requested = displayCurrency.uppercase()
    val resolvedRate = if (requested == "USD") 1.0 else latestRate["USD->$requested"]
    val resolvedCurrency = if (resolvedRate == null) "USD" else requested

    val monthStart = month.atDay(1).toString()
    val monthEnd = month.atEndOfMonth().toString()
    val prevMonth = month.minusMonths(1)
    val prevStart = prevMonth.atDay(1).toString()
    val prevEnd = prevMonth.atEndOfMonth().toString()

    val validPersonal = personal.filter { it.deletedAt == null && it.source == "personal" }
    fun convertedIn(start: String, end: String, direction: String): Double =
        validPersonal.filter {
            it.date in start..end && it.direction == direction && !isTransfer(it)
        }.sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }
    val incomeUsd = roundCents(convertedIn(monthStart, monthEnd, "in"))
    val expensesUsd = roundCents(convertedIn(monthStart, monthEnd, "out"))
    val prevIncome = convertedIn(prevStart, prevEnd, "in")
    val prevExpenses = convertedIn(prevStart, prevEnd, "out")
    val savingsRate = if (incomeUsd > 0) (incomeUsd - expensesUsd) / incomeUsd * 100.0 else 0.0
    val prevRate = if (prevIncome > 0) (prevIncome - prevExpenses) / prevIncome * 100.0 else null

    val monthEntries = validPersonal.filter { it.date in monthStart..monthEnd && !isTransfer(it) }
    val unconverted = monthEntries.count { usdOf(it.amount, it.currency, it.fxRateToUsd) == null }
    val transfers = validPersonal.count(::isTransfer)

    val spans = listOf(1 to 7, 8 to 14, 15 to 21, 22 to 28, 29 to month.lengthOfMonth())
    val weeks = spans.mapIndexed { index, (startDay, endDay) ->
        val inSpan = monthEntries.filter { it.date.takeLast(2).toIntOrNull() in startDay..endDay }
        WeekBucket(
            index = index,
            startDay = startDay,
            endDay = endDay,
            incomeUsd = roundCents(inSpan.filter { it.direction == "in" }.sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }),
            expensesUsd = roundCents(inSpan.filter { it.direction == "out" }.sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }),
        )
    }
    val daysElapsed = if (month == YearMonth.from(today)) today.dayOfMonth.coerceAtLeast(1) else month.lengthOfMonth()
    val avgSpendPerDayUsd = if (daysElapsed > 0) expensesUsd / daysElapsed else 0.0

    val categoryNames = categories.associate { it.id to it.name }
    val catTotals = LinkedHashMap<String?, Pair<Double, Int>>()
    for (entry in monthEntries.filter { it.direction == "out" }) {
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd) ?: continue
        val (sum, count) = catTotals[entry.categoryId] ?: (0.0 to 0)
        catTotals[entry.categoryId] = (sum + usd) to (count + 1)
    }
    val catRows = catTotals.map { (id, pair) ->
        CategorySpend(id, id?.let { categoryNames[it] } ?: "Uncategorized", roundCents(pair.first), pair.second)
    }.sortedByDescending { it.amountUsd }
    val categorySpends = if (catRows.size > 8) {
        val rest = catRows.drop(8)
        catRows.take(8) + CategorySpend(null, "Other", roundCents(rest.sumOf { it.amountUsd }), rest.sumOf { it.count })
    } else {
        catRows
    }

    val validLedger = ledger.filter { it.deletedAt == null && it.source == "ledger" }
    fun ledgerUsdInMonth(direction: String): Double =
        validLedger.filter { it.date in monthStart..monthEnd && it.direction == direction }
            .sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }
    val ledgerGaveUsd = roundCents(ledgerUsdInMonth("in"))
    val ledgerGotUsd = roundCents(ledgerUsdInMonth("out"))
    var owedUsd = 0.0
    var oweUsd = 0.0
    val domainLedger = validLedger.filter { it.date <= monthEnd }.map { it.toLedgerEntry() }
    for (contactId in domainLedger.mapNotNull { it.contactId }.distinct()) {
        // Audit H4: net per currency before USD conversion, never blended.
        for ((currency, rows) in domainLedger.filter { it.contactId == contactId }.groupBy { it.currency }) {
            val net = BalanceEngine.computeContactBalance(rows, contactId)
            if (kotlin.math.abs(net) < 0.01) continue
            val converted = usdOf(kotlin.math.abs(net), currency, null) ?: continue
            if (net > 0) owedUsd += converted else oweUsd += converted
        }
    }

    val monthExpenseIds = expenses.filter { it.deletedAt == null && it.date in monthStart..monthEnd }.map { it.id }.toSet()
    val expenseFx = expenses.associate { it.id to it.fxRateToUsd }
    val groupShareUsd = roundCents(
        shares.filter { it.userId == userId && it.splitExpenseId in monthExpenseIds }
            .sumOf { share -> usdOf(share.shareAmount, share.currency, expenseFx[share.splitExpenseId]) ?: 0.0 },
    )
    var settlementsNetUsd = 0.0
    for (settlement in settlements.filter { it.date in monthStart..monthEnd }) {
        val usd = usdOf(settlement.amount, settlement.currency, null) ?: continue
        when (settlement.toUserId) {
            userId -> settlementsNetUsd += usd
        }
        when (settlement.fromUserId) {
            userId -> settlementsNetUsd -= usd
        }
    }

    return AnalyticsCompactResult(
        month = month.toString(),
        incomeUsd = incomeUsd,
        expensesUsd = expensesUsd,
        savingsRate = savingsRate,
        dIncome = analyticsPercentChange(incomeUsd, prevIncome),
        dExpenses = analyticsPercentChange(expensesUsd, prevExpenses),
        dSavingsRatePp = prevRate?.let { savingsRate - it },
        weeks = weeks,
        avgSpendPerDayUsd = avgSpendPerDayUsd,
        categories = categorySpends,
        ledgerGaveUsd = ledgerGaveUsd,
        ledgerGotUsd = ledgerGotUsd,
        owedUsd = roundCents(owedUsd),
        oweUsd = roundCents(oweUsd),
        groupShareUsd = groupShareUsd,
        groupSettlementsNetUsd = roundCents(settlementsNetUsd),
        unconverted = unconverted,
        transfers = transfers,
        displayCurrency = resolvedCurrency,
        displayRate = resolvedRate ?: 1.0,
    )
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface AnalyticsDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun listLedgerEntries(userId: String): List<TransactionRow>
    suspend fun listGroups(): List<GroupRow>
    suspend fun listExpenses(groupIds: List<String>): List<SplitExpenseRow>
    suspend fun listShares(groupIds: List<String>): List<SplitShareRow>
    suspend fun listSettlements(groupIds: List<String>): List<SettlementRow>
    suspend fun listRates(userId: String): List<ExchangeRateRow>
}

class SupabaseAnalyticsDataSource : AnalyticsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listEntries(userId: String) = fetchAllPages { from, to -> postgrest["ledger_entries"].select {
        filter {
            eq("user_id", userId)
            eq("source", "personal")
        }
        order("date", Order.DESCENDING)
        range(from, to)
    }.decodeList<TransactionRow>() }

    override suspend fun listCategories(userId: String) = fetchAllPages { from, to -> postgrest["categories"].select {

        filter { eq("user_id", userId) }
        order("name", Order.ASCENDING)
            range(from, to)
        }.decodeList<CategoryRow>() }

    override suspend fun listAccounts(userId: String) = fetchAllPages { from, to -> postgrest["money_accounts"].select {

        filter { eq("user_id", userId) }
        order("name", Order.ASCENDING)
            range(from, to)
        }.decodeList<AccountRow>() }

    override suspend fun listLedgerEntries(userId: String) = fetchAllPages { from, to -> postgrest["ledger_entries"].select {
        filter {
            eq("user_id", userId)
            eq("source", "ledger")
        }
        order("date", Order.DESCENDING)
        range(from, to)
    }.decodeList<TransactionRow>() }

    // Group visibility is enforced by RLS (owner or member), not a user_id filter.
    override suspend fun listGroups() = fetchAllPages { from, to -> postgrest["groups"].select {
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<GroupRow>() }

    override suspend fun listExpenses(groupIds: List<String>): List<SplitExpenseRow> =
        if (groupIds.isEmpty()) emptyList() else fetchAllPages { from, to -> postgrest["split_expenses"].select {

            filter { isIn("group_id", groupIds.map { it as Any }) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<SplitExpenseRow>() }

    override suspend fun listShares(groupIds: List<String>): List<SplitShareRow> =
        if (groupIds.isEmpty()) emptyList() else fetchAllPages { from, to -> postgrest["split_shares"].select {

            filter { isIn("group_id", groupIds.map { it as Any }) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<SplitShareRow>() }

    override suspend fun listSettlements(groupIds: List<String>): List<SettlementRow> =
        if (groupIds.isEmpty()) emptyList() else fetchAllPages { from, to -> postgrest["settlements"].select {

            filter { isIn("group_id", groupIds.map { it as Any }) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<SettlementRow>() }

    override suspend fun listRates(userId: String) = fetchAllPages { from, to -> postgrest["exchange_rates"].select {
        filter { eq("user_id", userId) }
        order("as_of", Order.DESCENDING)
        range(from, to)
    }.decodeList<ExchangeRateRow>() }
}

/** Read-only: analytics never writes a row. */
class AnalyticsRepository(
    private val source: AnalyticsDataSource = SupabaseAnalyticsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to view analytics")
    },
    private val anchorProvider: () -> LocalDate = { LocalDate.now().withDayOfMonth(1) },
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) {
    suspend fun load(anchor: LocalDate? = null): Result<AnalyticsResult> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "analytics:$uid:$anchor") { loadUncached(anchor) }
    }

    suspend fun loadCompact(month: YearMonth, displayCurrency: String): Result<AnalyticsCompactResult> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "analytic:$uid:$month:${displayCurrency.uppercase()}") {
            loadCompactUncached(month, displayCurrency)
        }
    }

    private suspend fun loadCompactUncached(month: YearMonth, displayCurrency: String): Result<AnalyticsCompactResult> = runCatching {
        val id = userIdProvider()
        val groups = source.listGroups()
        val groupIds = groups.map { it.id }
        buildCompactAnalytics(
            personal = source.listEntries(id),
            ledger = source.listLedgerEntries(id),
            categories = source.listCategories(id),
            groups = groups,
            expenses = source.listExpenses(groupIds),
            shares = source.listShares(groupIds),
            settlements = source.listSettlements(groupIds),
            rates = source.listRates(id),
            userId = id,
            month = month,
            today = todayProvider(),
            displayCurrency = displayCurrency,
        )
    }

    private suspend fun loadUncached(anchor: LocalDate? = null): Result<AnalyticsResult> = runCatching {
        val id = userIdProvider()
        buildAnalytics(source.listEntries(id), source.listCategories(id), source.listAccounts(id), anchor ?: anchorProvider())
    }
}
