package com.ezfinance.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyMaskingTest {

    @Test
    fun `masked amounts render bullets for every value`() {
        val masked = FormatPreferences(masked = true)
        assertEquals("••••••", formatAmount(123456.78, masked))
        assertEquals("••••••", formatAmount(-50.0, masked))
        assertEquals("••••••", formatAmount(0.0, masked))
        assertEquals("INR ••••••", money("INR", 999.0, masked))
    }

    @Test
    fun `unmasked amounts keep digits and grouping`() {
        val plain = formatAmount(1234.5, FormatPreferences())
        assertEquals("1,234.50", plain)
        assertTrue(money("USD", 12.0, FormatPreferences()).startsWith("USD 12"))
    }

    @Test
    fun `normalized formatting prefs never carry the mask`() {
        // Masking is a local privacy gate only; stored formatting prefs stay clean.
        assertFalse(FormatPreferences(masked = true).normalized().masked)
    }
}
