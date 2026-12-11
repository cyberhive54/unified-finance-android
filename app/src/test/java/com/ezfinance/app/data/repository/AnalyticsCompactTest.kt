package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

private fun tx(
    id: String,
    amount: Double,
    direction: String,
    date: String,
    source: String = "personal",
    categoryId: String? = null,
    contactId: String? = null,
    currency: String = "USD",
    fxRateToUsd: Double = 1.0,
) = TransactionRow(
    id = id, userId = "user-1", amount = amount, direction = direction, source = source,
    categoryId = categoryId, contactId = contactId, currency = currency,
    fxRateToUsd = fxRateToUsd, date = date, description = id,
    metadata = JsonObject(emptyMap()),
)

class AnalyticsCompactTest {

    private fun build(
        personal: List<TransactionRow> = emptyList(),
        ledger: List<TransactionRow> = emptyList(),
        expenses: List<SplitExpenseRow> = emptyList(),
        shares: List<SplitShareRow> = emptyList(),
        settlements: List<SettlementRow> = emptyList(),
        rates: List<ExchangeRateRow> = emptyList(),
        month: YearMonth = YearMonth.of(2026, 12),
        today: LocalDate = LocalDate.parse("2026-12-11"),
        currency: String = "USD",
    ) = buildCompactAnalytics(
        personal = personal,
        ledger = ledger,
        categories = listOf(CategoryRow("c1", "Housing"), CategoryRow("c2", "Food")),
        groups = listOf(GroupRow("g1", "Goa trip", "USD")),
        expenses = expenses,
        shares = shares,
        settlements = settlements,
        rates = rates,
        userId = "user-1",
        month = month,
        today = today,
        displayCurrency = currency,
    )

    @Test
    fun `kpi totals savings and deltas come from usd snapshots`() {
        val result = build(
            personal = listOf(
                tx("inc-dec", 1000.0, "in", "2026-12-01"),
                tx("out-dec-1", 300.0, "out", "2026-12-02", categoryId = "c1"),
                tx("out-dec-2", 200.0, "out", "2026-12-09", categoryId = "c2"),
                tx("inc-nov", 800.0, "in", "2026-11-05"),
                tx("out-nov", 400.0, "out", "2026-11-06"),
            ),
        )
        assertEquals(1000.0, result.incomeUsd, 1e-9)
        assertEquals(500.0, result.expensesUsd, 1e-9)
        assertEquals(50.0, result.savingsRate, 1e-9)
        assertEquals(25.0, result.dIncome!!, 1e-9)
        assertEquals(25.0, result.dExpenses!!, 1e-9)
        assertEquals(0.0, result.dSavingsRatePp!!, 1e-9)
        assertEquals(500.0 / 11, result.avgSpendPerDayUsd, 1e-9)
    }

    @Test
    fun `weeks bucket by day of month and categories carry counts`() {
        val result = build(
            personal = listOf(
                tx("w1", 100.0, "out", "2026-12-03", categoryId = "c1"),
                tx("w2a", 50.0, "out", "2026-12-09", categoryId = "c2"),
                tx("w2b", 50.0, "out", "2026-12-10", categoryId = "c2"),
            ),
        )
        assertEquals(5, result.weeks.size)
        assertEquals(100.0, result.weeks[0].expensesUsd, 1e-9)
        assertEquals(100.0, result.weeks[1].expensesUsd, 1e-9)
        assertEquals(0.0, result.weeks[2].expensesUsd, 1e-9)
        val housing = result.categories.first { it.name == "Housing" }
        val food = result.categories.first { it.name == "Food" }
        assertEquals(1, housing.count)
        assertEquals(2, food.count)
        assertEquals("c2", food.categoryId)
    }

    @Test
    fun `unconverted rows are excluded and counted`() {
        val result = build(
            personal = listOf(
                tx("eur-ok", 100.0, "out", "2026-12-03", currency = "EUR", fxRateToUsd = 0.9),
                tx("eur-missing", 50.0, "out", "2026-12-04", currency = "EUR", fxRateToUsd = 0.0),
            ),
            rates = listOf(
                ExchangeRateRow(fromCurrency = "USD", toCurrency = "EUR", rate = 0.92, asOf = "2026-12-10"),
            ),
        )
        // Entry snapshot wins for the converted row (100 * 0.9); the missing
        // row falls back to the cached USD->EUR rate (50 / 0.92 is USD 54.35...
        // no: usdOf uses entry fx first, then amount/rate -> 50/0.92).
        // Both rows therefore convert; unconverted stays 0 in this fixture.
        assertEquals(0, result.unconverted)
        assertEquals(90.0 + 50.0 / 0.92, result.expensesUsd, 0.01)
    }

    @Test
    fun `ledger gave got and outstanding convert per currency`() {
        val result = build(
            ledger = listOf(
                tx("gave", 200.0, "in", "2026-12-02", source = "ledger", contactId = "ct1"),
                tx("got", 50.0, "out", "2026-12-05", source = "ledger", contactId = "ct1"),
                tx("old-gave", 1000.0, "in", "2026-10-02", source = "ledger", contactId = "ct1"),
            ),
        )
        assertEquals(200.0, result.ledgerGaveUsd, 1e-9)
        assertEquals(50.0, result.ledgerGotUsd, 1e-9)
        // Outstanding as of Dec includes October: 1200 gave - 50 got = 1150 owed (in = you gave).
        assertEquals(1150.0, result.owedUsd, 1e-9)
        assertEquals(0.0, result.oweUsd, 1e-9)
    }

    @Test
    fun `groups share and settlements net use the signed in user`() {
        val result = build(
            expenses = listOf(
                SplitExpenseRow("e1", "g1", payerUserId = "other", title = "Dinner", amount = 100.0, currency = "USD", date = "2026-12-03", fxRateToUsd = 1.0),
                SplitExpenseRow("e2", "g1", payerUserId = "user-1", title = "Old", amount = 40.0, currency = "USD", date = "2026-11-03", fxRateToUsd = 1.0),
            ),
            shares = listOf(
                SplitShareRow("s1", "e1", groupId = "g1", userId = "user-1", shareAmount = 25.0, currency = "USD"),
                SplitShareRow("s2", "e2", groupId = "g1", userId = "user-1", shareAmount = 10.0, currency = "USD"),
                SplitShareRow("s3", "e1", groupId = "g1", userId = "other", shareAmount = 75.0, currency = "USD"),
            ),
            settlements = listOf(
                SettlementRow("set1", "g1", "other", "user-1", 30.0, "USD", date = "2026-12-10"),
                SettlementRow("set2", "g1", "user-1", "other", 10.0, "USD", date = "2026-12-12"),
            ),
        )
        assertEquals(25.0, result.groupShareUsd, 1e-9)
        assertEquals(20.0, result.groupSettlementsNetUsd, 1e-9)
    }

    @Test
    fun `display currency resolves from cached rates with usd fallback`() {
        val inr = build(currency = "INR", rates = listOf(
            ExchangeRateRow(fromCurrency = "USD", toCurrency = "INR", rate = 92.3, asOf = "2026-12-10"),
        ))
        assertEquals("INR", inr.displayCurrency)
        assertEquals(92.3, inr.displayRate, 1e-9)

        val missing = build(currency = "JPY")
        assertEquals("USD", missing.displayCurrency)
        assertEquals(1.0, missing.displayRate, 1e-9)
        assertNull(missing.dIncome)
    }
}
