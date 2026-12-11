package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.TransactionRow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private class FakeAnalyticsSource(
    private val entries: List<TransactionRow>,
    private val categories: List<CategoryRow> = emptyList(),
    private val accounts: List<AccountRow> = emptyList(),
) : AnalyticsDataSource {
    override suspend fun listEntries(userId: String) = entries
    override suspend fun listCategories(userId: String) = categories
    override suspend fun listAccounts(userId: String) = accounts
    override suspend fun listLedgerEntries(userId: String) = emptyList<com.ezfinance.app.data.model.TransactionRow>()
    override suspend fun listGroups() = emptyList<com.ezfinance.app.data.model.GroupRow>()
    override suspend fun listExpenses(groupIds: List<String>) = emptyList<com.ezfinance.app.data.model.SplitExpenseRow>()
    override suspend fun listShares(groupIds: List<String>) = emptyList<com.ezfinance.app.data.model.SplitShareRow>()
    override suspend fun listSettlements(groupIds: List<String>) = emptyList<com.ezfinance.app.data.model.SettlementRow>()
    override suspend fun listRates(userId: String) = emptyList<com.ezfinance.app.data.model.ExchangeRateRow>()
}

private fun entry(
    id: String,
    amount: Double,
    direction: String,
    date: String,
    categoryId: String? = null,
    accountId: String? = null,
    fxRateToUsd: Double = 1.0,
    transferPairId: String? = null,
    deletedAt: String? = null,
    transferFlag: Boolean = false,
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = "personal",
    accountId = accountId,
    categoryId = categoryId,
    currency = "USD",
    fxRateToUsd = fxRateToUsd,
    date = date,
    transferPairId = transferPairId,
    deletedAt = deletedAt,
    metadata = if (transferFlag) JsonObject(mapOf("transfer" to JsonPrimitive(true))) else JsonObject(emptyMap()),
)

class AnalyticsRepositoryTest {

    private val webFixture = listOf(
        entry("salary", 2000.0, "in", "2026-11-01"),
        entry("rent", 800.0, "out", "2026-11-05", categoryId = "c1", accountId = "a1"),
        entry("old", 100.0, "out", "2026-10-05", categoryId = "c1", accountId = "a1"),
        entry("transfer", 50.0, "out", "2026-11-06", transferFlag = true),
    )

    @Test
    fun `web golden fixture produces six months and anchor-only buckets`() = runBlocking {
        val result = AnalyticsRepository(
            FakeAnalyticsSource(
                webFixture,
                listOf(CategoryRow("c1", "Housing")),
                listOf(AccountRow("a1", "user-1", "Bank", "checking", "USD", 0.0)),
            ),
            { "user-1" },
            { LocalDate.parse("2026-11-15") },
        ).load().getOrThrow()

        assertEquals(6, result.monthly.size)
        assertEquals("Jun", result.monthly.first().month)
        assertEquals("Nov", result.monthly.last().month)
        assertEquals(0.0, result.monthly[4].income, 1e-9)
        assertEquals(100.0, result.monthly[4].expenses, 1e-9)
        assertEquals(2000.0, result.monthly[5].income, 1e-9)
        assertEquals(800.0, result.monthly[5].expenses, 1e-9)
        assertEquals(listOf(Bucket("Housing", 800.0)), result.byCategory)
        assertEquals(listOf(Bucket("Bank", 800.0)), result.byAccount)
        assertEquals(1, result.transfers)
    }

    @Test
    fun `anchor month drives buckets while the trend ends at the anchor`() {
        val result = buildAnalytics(
            listOf(
                entry("now", 30.0, "out", "2026-01-10", categoryId = "c1", accountId = "a1"),
                entry("later", 90.0, "out", "2026-02-10", categoryId = "c1", accountId = "a1"),
            ),
            listOf(CategoryRow("c1", "Housing")),
            listOf(AccountRow("a1", "user-1", "Bank", "checking", "USD", 0.0)),
            LocalDate.parse("2026-01-15"),
        )
        assertEquals("Aug", result.monthly.first().month)
        assertEquals("Jan", result.monthly.last().month)
        assertEquals(30.0, result.byCategory.first().value, 1e-9)
        assertEquals(30.0, result.byAccount.first().value, 1e-9)
    }

    @Test
    fun `missing USD snapshot is excluded instead of assuming a one to one rate`() {
        val result = buildAnalytics(
            listOf(
                entry("eur", 100.0, "out", "2026-11-02", fxRateToUsd = 0.9, categoryId = "c1")
                    .copy(currency = "EUR"),
                entry("missing", 20.0, "out", "2026-11-03", fxRateToUsd = 0.0, categoryId = "c1")
                    .copy(currency = "EUR"),
            ),
            listOf(CategoryRow("c1", "Housing")),
            emptyList(),
            LocalDate.parse("2026-11-15"),
        )
        assertEquals(90.0, result.monthly.last().expenses, 1e-9)
        assertEquals(90.0, result.byCategory.first().value, 1e-9)
        assertEquals(1, result.unconverted)
    }

    @Test
    fun `transfers and deleted rows never enter buckets but transfers are counted`() {
        val result = buildAnalytics(
            listOf(
                entry("pair", 50.0, "out", "2026-11-06", transferPairId = "x"),
                entry("flag", 20.0, "out", "2026-11-07", transferFlag = true),
                entry("deleted", 70.0, "out", "2026-11-08", deletedAt = "2026-11-09"),
                entry("ledger", 40.0, "out", "2026-11-09").copy(source = "ledger"),
            ),
            emptyList(),
            emptyList(),
            LocalDate.parse("2026-11-15"),
        )
        assertEquals(2, result.transfers)
        assertEquals(0.0, result.monthly.last().expenses, 1e-9)
        assertTrue(result.byCategory.isEmpty())
    }

    @Test
    fun `unknown category and account use the locked fallback labels`() {
        val result = buildAnalytics(
            listOf(entry("e", 12.0, "out", "2026-11-01")),
            emptyList(),
            emptyList(),
            LocalDate.parse("2026-11-15"),
        )
        assertEquals("Uncategorized", result.byCategory.first().name)
        assertEquals("Unspecified", result.byAccount.first().name)
    }

    @Test
    fun `delta guards match web parity and never invent a baseline`() {
        assertNull(analyticsPercentChange(100.0, 0.0))
        assertEquals(50.0, analyticsPercentChange(150.0, 100.0)!!, 1e-9)
        assertEquals(-50.0, analyticsPercentChange(50.0, 100.0)!!, 1e-9)
        // Web divides by abs(previous), keeping the sign of the change itself.
        assertEquals(-50.0, analyticsPercentChange(-150.0, -100.0)!!, 1e-9)
        assertFalse(AnalyticsTokens.ORDER.isEmpty())
        assertTrue(AnalyticsTokens.ORDER.contains("chartSecondary"))
    }
}
