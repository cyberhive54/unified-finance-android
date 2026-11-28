package com.ezfinance.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltersTest {

    private val today = "2026-11-28"

    @Test
    fun `all preset applies no date filter`() {
        assertEquals(FilterRange.None, resolveDateRange(DatePreset.ALL, today, null, null))
        assertTrue(matchesDate("2000-01-01", FilterRange.None))
    }

    @Test
    fun `this month uses the calendar month bounds`() {
        val range = resolveDateRange(DatePreset.THIS_MONTH, today, null, null)
        assertEquals(FilterRange.Range(DateRange("2026-11-01", "2026-11-28")), range)
        assertTrue(matchesDate("2026-11-01", range))
        assertFalse(matchesDate("2026-10-31", range))
    }

    @Test
    fun `rolling presets are inclusive of today and the 30 day window`() {
        val range30 = resolveDateRange(DatePreset.LAST_30_DAYS, today, null, null)
        assertEquals(DateRange("2026-10-30", today), (range30 as FilterRange.Range).range)
        assertTrue(matchesDate("2026-10-30", range30))
        assertFalse(matchesDate("2026-10-29", range30))

        val range90 = resolveDateRange(DatePreset.LAST_90_DAYS, today, null, null)
        assertEquals("2026-08-31", (range90 as FilterRange.Range).range.from)
    }

    @Test
    fun `incomplete or inverted custom range selects no rows`() {
        assertEquals(FilterRange.NoRows, resolveDateRange(DatePreset.CUSTOM, today, null, null))
        assertEquals(FilterRange.NoRows, resolveDateRange(DatePreset.CUSTOM, today, "2026-11-20", null))
        assertEquals(FilterRange.NoRows, resolveDateRange(DatePreset.CUSTOM, today, "2026-11-20", "2026-11-01"))
        assertFalse(matchesDate(today, FilterRange.NoRows))

        val valid = resolveDateRange(DatePreset.CUSTOM, today, "2026-11-01", "2026-11-15")
        assertTrue(matchesDate("2026-11-15", valid))
        assertFalse(matchesDate("2026-11-16", valid))
    }
}
