package com.ezfinance.app.ui.feature.reports

import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.feature.reports.GroupsReportRow
import com.ezfinance.app.ui.feature.reports.LedgerReportRow
import com.ezfinance.app.ui.feature.reports.PersonalReportRow
import com.ezfinance.app.ui.feature.reports.ReportTabs.COMBINED
import com.ezfinance.app.ui.feature.reports.ReportTabs.GROUPS
import com.ezfinance.app.ui.feature.reports.ReportTabs.LEDGER
import com.ezfinance.app.ui.feature.reports.ReportTabs.PERSONAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun snapshot(
    personalCount: Int = 2,
    ledgerCount: Int = 1,
    groupsCount: Int = 3,
    unconverted: Int = 0,
) = ReportsSnapshot(
    personal = ConversionResult<PersonalReportRow>(emptyList(), 100.0, 0),
    ledger = ConversionResult<LedgerReportRow>(emptyList(), 40.0, 0),
    groups = ConversionResult<GroupsReportRow>(emptyList(), 0.0, 0),
    combined = listOf(
        CombinedRow("personal", "Personal finance", personalCount, "Income and expenses", 100.0, "transactions", "View transactions"),
        CombinedRow("ledger", "Ledger", ledgerCount, "Money owed", 40.0, "ledger", "View ledger"),
        CombinedRow("groups", "Groups", groupsCount, "Shared expenses", 0.0, "groups", "View groups"),
    ),
    unconverted = unconverted,
    displayCurrency = "USD",
)

class ReportsViewModelTest {

    @Test
    fun `all four tabs are present and labelled`() {
        assertEquals(listOf(COMBINED, PERSONAL, LEDGER, GROUPS), ReportTabs.ALL)
        assertEquals("Personal finance", tabLabel(PERSONAL))
        assertEquals("Combined", tabLabel(COMBINED))
        assertEquals("Ledger", tabLabel(LEDGER))
        assertEquals("Groups", tabLabel(GROUPS))
    }

    @Test
    fun `preset labels cover the unified five`() {
        assertEquals("All dates", presetLabel(DatePreset.ALL))
        assertEquals("This month", presetLabel(DatePreset.THIS_MONTH))
        assertEquals("Last 30 days", presetLabel(DatePreset.LAST_30_DAYS))
        assertEquals("Last 90 days", presetLabel(DatePreset.LAST_90_DAYS))
        assertEquals("Custom range", presetLabel(DatePreset.CUSTOM))
    }

    @Test
    fun `summary uses record counts and never adds module amounts`() {
        val summary = reportSummary(COMBINED, snapshot()).toMap()
        assertEquals("6", summary["Records"])
        assertEquals("3", summary["Sources"])
        assertNull(summary.keys.firstOrNull { it.contains("total", ignoreCase = true) })

        val personal = reportSummary(PERSONAL, snapshot()).toMap()
        assertEquals("0", personal["Transactions"])
        assertEquals("0", personal["Unconverted"])
    }

    @Test
    fun `missing snapshot yields empty summaries without throwing`() {
        ReportTabs.ALL.forEach { tab ->
            assertEquals(emptyMap<String, String>(), reportSummary(tab, null).toMap())
        }
        assertNull(unconvertedMessage(0))
        assertEquals("2 rows could not be converted. No 1:1 fallback was applied.", unconvertedMessage(2))
    }

    private fun personalRow(id: String, type: String, converted: Double?) = ConvertedRow(
        row = PersonalReportRow(id, "2026-12-01", id, "Food", type, 100.0, "USD"),
        amount = converted,
        original = 100.0,
        currency = "USD",
    )

    private fun ledgerRow(id: String, typeLabel: String, converted: Double?) = ConvertedRow(
        row = LedgerReportRow(id, "2026-12-01", "Ramesh", typeLabel, id, 100.0, "USD"),
        amount = converted,
        original = 100.0,
        currency = "USD",
    )

    @Test
    fun `money strip sums converted rows per direction`() {
        val snap = snapshot().copy(
            personal = ConversionResult(
                items = listOf(
                    personalRow("i1", "Income", 1000.0),
                    personalRow("e1", "Expense", 300.0),
                    personalRow("e2", "Expense", 200.0),
                ),
                total = null,
                unconverted = 0,
            ),
        )
        val strip = reportStripValues(PERSONAL, snap)
        assertEquals(listOf("Income", "Spent", "Net"), strip.map { it.label })
        assertEquals(1000.0, strip[0].amount!!, 1e-9)
        assertEquals(500.0, strip[1].amount!!, 1e-9)
        assertEquals(500.0, strip[2].amount!!, 1e-9)
    }

    @Test
    fun `unconverted direction yields null instead of a partial total`() {
        val snap = snapshot().copy(
            personal = ConversionResult(
                items = listOf(
                    personalRow("i1", "Income", 1000.0),
                    personalRow("e1", "Expense", null),
                ),
                total = null,
                unconverted = 1,
            ),
        )
        val strip = reportStripValues(PERSONAL, snap)
        assertEquals(1000.0, strip[0].amount!!, 1e-9)
        assertNull(strip[1].amount)
        assertNull(strip[2].amount)
    }

    @Test
    fun `ledger strip nets gave minus got and groups strip counts settlements`() {
        val snap = snapshot().copy(
            ledger = ConversionResult(
                items = listOf(
                    ledgerRow("g1", "You Gave", 200.0),
                    ledgerRow("g2", "You Got", 50.0),
                ),
                total = null,
                unconverted = 0,
            ),
        )
        val ledger = reportStripValues(LEDGER, snap)
        assertEquals(200.0, ledger[0].amount!!, 1e-9)
        assertEquals(50.0, ledger[1].amount!!, 1e-9)
        assertEquals(150.0, ledger[2].amount!!, 1e-9)

        val groups = reportStripValues(GROUPS, snapshot(groupsCount = 5))
        // snapshot() groups items are empty; settlements = combined records(5) - items(0).
        assertEquals(5, groups[1].count)
        assertEquals(0, groups[2].count)
    }
}
