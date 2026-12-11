package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.TransactionRow
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.LocalDate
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

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface AnalyticsDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun listAccounts(userId: String): List<AccountRow>
}

class SupabaseAnalyticsDataSource : AnalyticsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listEntries(userId: String) = postgrest["ledger_entries"].select {
        filter {
            eq("user_id", userId)
            eq("source", "personal")
        }
        order("date", Order.DESCENDING)
        limit(1000)
    }.decodeList<TransactionRow>()

    override suspend fun listCategories(userId: String) = postgrest["categories"].select {
        filter { eq("user_id", userId) }
        order("name", Order.ASCENDING)
    }.decodeList<CategoryRow>()

    override suspend fun listAccounts(userId: String) = postgrest["money_accounts"].select {
        filter { eq("user_id", userId) }
        order("name", Order.ASCENDING)
    }.decodeList<AccountRow>()
}

/** Read-only: analytics never writes a row. */
class AnalyticsRepository(
    private val source: AnalyticsDataSource = SupabaseAnalyticsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to view analytics")
    },
    private val anchorProvider: () -> LocalDate = { LocalDate.now().withDayOfMonth(1) },
) {
    suspend fun load(anchor: LocalDate? = null): Result<AnalyticsResult> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "analytics:$uid:$anchor") { loadUncached(anchor) }
    }

    private suspend fun loadUncached(anchor: LocalDate? = null): Result<AnalyticsResult> = runCatching {
        val id = userIdProvider()
        buildAnalytics(source.listEntries(id), source.listCategories(id), source.listAccounts(id), anchor ?: anchorProvider())
    }
}
