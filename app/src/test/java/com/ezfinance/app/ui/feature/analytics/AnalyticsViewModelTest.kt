package com.ezfinance.app.ui.feature.analytics

import com.ezfinance.app.data.repository.AnalyticsResult
import com.ezfinance.app.data.repository.Bucket
import com.ezfinance.app.data.repository.MonthlyPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun result(vararg months: MonthlyPoint) = AnalyticsResult(
    monthly = months.toList(),
    byCategory = listOf(Bucket("Housing", 800.0)),
    byAccount = listOf(Bucket("Bank", 800.0)),
    transfers = 0,
    availableYears = listOf(2025, 2026),
)

class AnalyticsViewModelTest {

    @Test
    fun `delta formatting never renders a fall as positive zero`() {
        assertNull(formatDelta(null))
        assertEquals("+50.0%", formatDelta(50.0))
        assertEquals("-50.0%", formatDelta(-50.0))
        assertEquals("-0.1%", formatDelta(-0.01))
        assertEquals("0.0%", formatDelta(0.0))
    }

    @Test
    fun `year options merge anchor year with data years in order`() {
        assertEquals(listOf(2024, 2025, 2026), yearOptions(listOf(2025, 2026), anchorYear = 2026, selectedYear = 2024))
        assertEquals(listOf(2026), yearOptions(emptyList(), anchorYear = 2026, selectedYear = 2026))
    }

    @Test
    fun `kpis derive savings and net from the last two months only`() {
        val data = result(
            MonthlyPoint("May", "2026-05", 0.0, 0.0),
            MonthlyPoint("Jun", "2026-06", 0.0, 0.0),
            MonthlyPoint("Jul", "2026-07", 0.0, 0.0),
            MonthlyPoint("Aug", "2026-08", 0.0, 0.0),
            MonthlyPoint("Sep", "2026-09", 0.0, 0.0),
            MonthlyPoint("Oct", "2026-10", 1000.0, 900.0),
            MonthlyPoint("Nov", "2026-11", 2000.0, 800.0),
        )
        val kpis = analyticsKpis(data)
        assertEquals(2000.0, kpis.income, 1e-9)
        assertEquals(800.0, kpis.expenses, 1e-9)
        assertEquals(60.0, kpis.savingsRate, 1e-9)
        assertEquals(1200.0, kpis.net, 1e-9)
        assertEquals(100.0, kpis.deltas["income"]!!, 1e-9)
        assertEquals(-11.111, kpis.deltas["expenses"]!!, 0.001)
        assertEquals(500.0, kpis.deltas["savingsRate"]!!, 1e-9)
        assertEquals(1100.0, kpis.deltas["net"]!!, 1e-9)
    }

    @Test
    fun `empty baseline produces no delta instead of a false hundred percent`() {
        val data = result(
            MonthlyPoint("Oct", "2026-10", 0.0, 0.0),
            MonthlyPoint("Nov", "2026-11", 500.0, 200.0),
        )
        val kpis = analyticsKpis(data)
        assertNull(kpis.deltas["income"])
        assertNull(kpis.deltas["expenses"])
        assertEquals(60.0, kpis.savingsRate, 1e-9)
    }
}
