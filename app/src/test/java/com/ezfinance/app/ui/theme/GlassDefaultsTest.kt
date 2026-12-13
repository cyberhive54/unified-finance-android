package com.ezfinance.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassDefaultsTest {

    @Test
    fun `standard glass prefs are the shipped recipe`() {
        assertTrue(StandardGlassPrefs.refraction)
        assertEquals(100, StandardGlassPrefs.blurPct)
        assertEquals(2f, StandardGlassPrefs.rimDp, 0f)
        assertEquals(100, StandardGlassPrefs.tintPct)
        assertEquals(StandardGlassPrefs, GlassPrefs())
    }

    @Test
    fun `default theme preferences map to standard glass`() {
        assertEquals(StandardGlassPrefs, ThemePreferences().toGlassPrefs())
    }
}
