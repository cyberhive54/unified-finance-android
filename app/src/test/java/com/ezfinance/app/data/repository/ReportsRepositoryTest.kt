package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.feature.reports.Convertible
import com.ezfinance.app.ui.feature.reports.ReportContactRow
import com.ezfinance.app.ui.feature.reports.convertRows
import com.ezfinance.app.ui.feature.reports.groupsRows
import com.ezfinance.app.ui.feature.reports.ledgerRows
import com.ezfinance.app.ui.feature.reports.personalRows
import com.ezfinance.app.ui.feature.reports.reportMoney
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"

private fun entry(
    id: String,
    amount: Double,
    direction: String = "out",
    date: String = TODAY,
    source: String = "personal",
    categoryId: String? = null,
    contactId: String? = null,
    fx: Double = 1.0,
    transferPair: String? = null,
    deleted: String? = null,
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = source,
    categoryId = categoryId,
    contactId = contactId,
    currency = "USD",
    fxRateToUsd = fx,
    date = date,
    transferPairId = transferPair,
    deletedAt = deleted,
    metadata = JsonObject(emptyMap()),
)

private class FakeReportsSource(
    private val personal: List<TransactionRow> = emptyList(),
    private val ledger: List<TransactionRow> = emptyList(),
    private val categories: List<CategoryRow> = emptyList(),
    private val contacts: List<ReportContactRow> = emptyList(),
    private val groups: List<GroupRow> = emptyList(),
    private val expenses: List<SplitExpenseRow> = emptyList(),
    private val settlements: List<SettlementRow> = emptyList(),
    private val rates: List<ExchangeRateRow> = emptyList(),
) : ReportsDataSource {
    override suspend fun personalEntries(userId: String) = personal
    override suspend fun ledgerEntries(userId: String) = ledger
    override suspend fun categories(userId: String) = categories
    override suspend fun contacts(userId: String) = contacts
    override suspend fun groups(userId: String) = groups
    override suspend fun expenses(userId: String, groupIds: List<String>) =
        expenses.filter { it.groupId in groupIds }
    override suspend fun settlements(userId: String, groupIds: List<String>) =
        settlements.filter { it.groupId in groupIds }
    override suspend fun rates(userId: String) = rates
}

class ReportsRepositoryTest {

    @Test
    fun `date presets use the unified five and incomplete custom selects no rows`() = runBlocking {
        val source = FakeReportsSource(
            personal = listOf(entry("e1", 10.0), entry("old", 10.0, date = "2026-10-01")),
        )
        val repo = ReportsRepository(source, { "user-1" }, { TODAY })
        val all = repo.load(DatePreset.ALL, null, null, "USD").getOrThrow()
        assertEquals(2, all.personal.items.size)

        val thisMonth = repo.load(DatePreset.THIS_MONTH, null, null, "USD").getOrThrow()
        assertEquals(1, thisMonth.personal.items.size)

        val incomplete = repo.load(DatePreset.CUSTOM, "2026-11-20", null, "USD").getOrThrow()
        assertTrue(incomplete.personal.items.isEmpty())
        assertTrue(incomplete.combined.all { it.records == 0 })
    }

    @Test
    fun `personal rows exclude transfers deleted and non personal sources`() {
        val rows = personalRows(
            listOf(
                entry("ok", 20.0, categoryId = "c1"),
                entry("transfer", 20.0, transferPair = "x"),
                entry("deleted", 20.0, deleted = TODAY),
                entry("ledger", 20.0, source = "ledger"),
            ),
            listOf(CategoryRow("c1", "Groceries")),
            FilterRange.None,
        )
        assertEquals(1, rows.size)
        assertEquals("Groceries", rows.first().category)
        assertEquals("Expense", rows.first().type)
        assertEquals("Uncategorized", personalRows(listOf(entry("x", 1.0)), emptyList(), FilterRange.None).first().category)
    }

    @Test
    fun `ledger labels follow the canonical direction mapping`() {
        val rows = ledgerRows(
            listOf(
                entry("gave", 10.0, direction = "in", source = "ledger", contactId = "p1"),
                entry("got", 10.0, direction = "out", source = "ledger"),
            ),
            listOf(ReportContactRow("p1", "Ranjheya")),
            FilterRange.None,
        )
        assertEquals("You Gave", rows[0].typeLabel)
        assertEquals("Ranjheya", rows[0].contact)
        assertEquals("You Got", rows[1].typeLabel)
        assertEquals("Unspecified", rows[1].contact)
    }

    @Test
    fun `groups rows and settlement counts respect the range`() {
        val groups = listOf(GroupRow("g1", "Weekend"))
        val expenses = listOf(
            SplitExpenseRow("e1", "g1", title = "Dinner", amount = 100.0, currency = "USD", date = TODAY),
            SplitExpenseRow("e2", "g1", title = "Old", amount = 50.0, currency = "USD", date = "2026-10-01"),
        )
        val settlements = listOf(
            SettlementRow("s1", "g1", "u1", "u2", 20.0, "USD", TODAY),
            SettlementRow("s2", "g1", "u1", "u2", 10.0, "USD", "2026-10-01"),
        )
        val result = groupsRows(groups, expenses, settlements, FilterRange.None)
        assertEquals(2, result.rows.size)
        assertEquals("Weekend", result.rows.first().groupName)
        assertEquals(2, result.settlements)
    }

    @Test
    fun `conversion is explicit null when the snapshot or rate is missing`() {
        val rows = listOf(
            Convertible("a", 100.0, "EUR", TODAY, 0.9),
            Convertible("b", 50.0, "EUR", TODAY, null),
        )
        val usd = convertRows(rows, { it }, emptyList(), "USD")
        assertEquals(90.0, usd.items[0].amount!!, 1e-9)
        assertNull(usd.items[1].amount)
        assertNull(usd.total)
        assertEquals(1, usd.unconverted)
        assertEquals("Unconverted", reportMoney(null, "USD"))

        val eurRates = listOf(ExchangeRateRow("USD", "EUR", 0.9, "2026-11-01"))
        val usdSource = Convertible("c", 100.0, "USD", TODAY, 1.0)
        val eur = convertRows(listOf(usdSource), { it }, eurRates, "EUR")
        assertEquals(90.0, eur.items.first().amount!!, 1e-9)
        assertTrue(convertRows(listOf(usdSource), { it }, emptyList(), "EUR").items.first().amount == null)
    }

    @Test
    fun `combined rows never add module amounts together`() = runBlocking {
        val result = ReportsRepository(
            FakeReportsSource(personal = listOf(entry("p", 100.0)), ledger = listOf(entry("l", 40.0, source = "ledger"))),
            { "user-1" },
            { TODAY },
        ).load(DatePreset.ALL, null, null, "USD").getOrThrow()

        assertEquals(3, result.combined.size)
        assertEquals(result.personal.total, result.combined.first { it.key == "personal" }.total)
        assertEquals(result.ledger.total, result.combined.first { it.key == "ledger" }.total)
        assertEquals(0.0, result.combined.first { it.key == "groups" }.total!!, 1e-9)
        assertTrue(result.combined.none { it.total != null && it.total == 140.0 })
    }
}
