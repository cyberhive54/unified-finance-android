package com.ezfinance.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverviewCacheTest {

    @Test
    fun `cached overview round-trips through json`() {
        val snapshot = OverviewSnapshot(
            kpis = KpiSet(
                balanceByCurrency = mapOf("INR" to 184250.0),
                incomeByCurrency = mapOf("INR" to 92400.0),
                expensesByCurrency = mapOf("INR" to 48210.0),
                owedByCurrency = mapOf("INR" to 24600.0),
                oweByCurrency = mapOf("INR" to 7150.0),
            ),
            budgets = listOf(ProgressItem("b1", "Food", "INR", 84.0, "84% used", spent = 6720.0, total = 8000.0)),
            goals = listOf(ProgressItem("g1", "Bike fund", "INR", 71.0, "71% · active", spent = 49700.0, total = 70000.0, deadline = "2027-01-15")),
            activity = emptyList(),
            groupNets = listOf(GroupNetItem("grp", "Goa trip", "INR", 2410.0)),
            accounts = listOf(OverviewAccountItem("a1", "HDFC Bank", "INR", 101340.0, "2026-12-11", "XX4821")),
            contacts = listOf(ContactBalanceItem("c1", "Ramesh Kumar", 12400.0, "INR")),
            recent = listOf(RecentTxItem("t1", "Salary", "Salary", "2026-12-01", 92400.0, "INR", "in")),
            dueBills = listOf(DueBillItem("bill1", "Power bill", "2026-12-12", 1840.0, "INR")),
        )
        val cached = CachedOverview(fetchedAtMs = 1765500000000L, snapshot = snapshot)
        assertEquals(cached, decodeCachedOverview(encodeCachedOverview(cached)))
    }

    @Test
    fun `corrupt cache payload decodes to null`() {
        assertNull(decodeCachedOverview("not json"))
        assertNull(decodeCachedOverview("{}"))
    }

    @Test
    fun `cache keys are scoped per user and month`() {
        assertEquals("overview:user-1:2026-12", overviewCacheKey("user-1", "2026-12"))
    }
}
