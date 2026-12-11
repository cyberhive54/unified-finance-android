package com.ezfinance.app.data.repository

import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.feature.reports.CombinedRow
import com.ezfinance.app.ui.feature.reports.ConversionResult
import com.ezfinance.app.ui.feature.reports.ConvertedRow
import com.ezfinance.app.ui.feature.reports.GroupsReportRow
import com.ezfinance.app.ui.feature.reports.LedgerReportRow
import com.ezfinance.app.ui.feature.reports.PersonalReportRow
import com.ezfinance.app.ui.feature.reports.ReportsSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportsCacheTest {

    @Test
    fun `cached reports round-trip through json`() {
        val snapshot = ReportsSnapshot(
            personal = ConversionResult(
                items = listOf(
                    ConvertedRow(
                        PersonalReportRow("t1", "2026-12-01", "Salary", "Salary", "Income", 92400.0, "INR"),
                        amount = 1001.08, original = 92400.0, currency = "INR",
                    ),
                ),
                total = 1001.08, unconverted = 0,
            ),
            ledger = ConversionResult(emptyList(), 0.0, 0),
            groups = ConversionResult(
                items = listOf(
                    ConvertedRow(
                        GroupsReportRow("e1", "g1", "Goa trip", "2026-12-04", "Beach shack dinner", "equal", 2400.0, "INR"),
                        amount = 26.0, original = 2400.0, currency = "INR",
                    ),
                ),
                total = 26.0, unconverted = 0,
            ),
            combined = listOf(
                CombinedRow("personal", "Personal finance", 128, "Income and expenses", 805.86, "transactions", "View transactions"),
            ),
            unconverted = 0,
            displayCurrency = "USD",
        )
        val cached = CachedReports(fetchedAtMs = 1765500000000L, snapshot = snapshot)
        assertEquals(cached, decodeCachedReports(encodeCachedReports(cached)))
    }

    @Test
    fun `corrupt cache payload decodes to null`() {
        assertNull(decodeCachedReports("not json"))
        assertNull(decodeCachedReports("{}"))
    }

    @Test
    fun `cache keys scope user preset range and currency`() {
        assertEquals(
            "reports:user-1:THIS_MONTH:-:-:INR",
            reportsCacheKey("user-1", DatePreset.THIS_MONTH, null, null, "INR"),
        )
        assertEquals(
            "reports:user-1:CUSTOM:2026-01-01:2026-01-31:USD",
            reportsCacheKey("user-1", DatePreset.CUSTOM, "2026-01-01", "2026-01-31", "usd"),
        )
    }
}
