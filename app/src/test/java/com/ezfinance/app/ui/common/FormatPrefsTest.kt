package com.ezfinance.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatPrefsTest {

    @Test
    fun `en-IN groups amounts Indian style`() {
        val prefs = FormatPreferences(numberLocale = "en-IN")
        assertEquals("1,23,456.78", formatAmount(123456.78, prefs))
    }

    @Test
    fun `en-US groups amounts internationally`() {
        val prefs = FormatPreferences(numberLocale = "en-US")
        assertEquals("123,456.78", formatAmount(123456.78, prefs))
    }

    @Test
    fun `de-DE uses dot grouping and comma decimal`() {
        val prefs = FormatPreferences(numberLocale = "de-DE")
        assertEquals("123.456,78", formatAmount(123456.78, prefs))
    }

    @Test
    fun `money keeps the currency code first`() {
        val prefs = FormatPreferences(numberLocale = "en-IN")
        assertEquals("INR 1,23,456.78", money("INR", 123456.78, prefs))
        assertEquals("USD 123,456.78", money("USD", 123456.78))
    }

    @Test
    fun `date formats render dmy mdy ymd`() {
        assertEquals("31/01/2026", formatDateIso("2026-01-31", FormatPreferences(dateFormat = "dmy")))
        assertEquals("01/31/2026", formatDateIso("2026-01-31", FormatPreferences(dateFormat = "mdy")))
        assertEquals("2026-01-31", formatDateIso("2026-01-31", FormatPreferences(dateFormat = "ymd")))
    }

    @Test
    fun `invalid dates pass through instead of crashing`() {
        assertEquals("not-a-date", formatDateIso("not-a-date", FormatPreferences()))
        assertEquals("—", formatDateIso(null, FormatPreferences()))
        assertEquals("—", formatDateIso("", FormatPreferences()))
    }

    @Test
    fun `stored values normalize to the allowed sets`() {
        val prefs = FormatPreferences(
            defaultCurrency = "inr",
            numberLocale = "xx-YY",
            dateFormat = "bogus",
            weekStart = 7,
            timezone = " ",
        ).normalized()
        assertEquals("INR", prefs.defaultCurrency)
        assertEquals("en-US", prefs.numberLocale)
        assertEquals("locale", prefs.dateFormat)
        assertEquals(1, prefs.weekStart)
        assertEquals("UTC", prefs.timezone)
    }
}
