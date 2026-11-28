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
}
