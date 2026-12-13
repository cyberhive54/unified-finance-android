package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockMorphTest {

    private val fullWidth = 360f

    @Test
    fun `expanded fraction keeps the full bar width and height`() {
        assertEquals(fullWidth, dockMorphBarWidthDp(fullWidth, 0f), 0.001f)
        assertEquals(60f, dockMorphBarHeightDp(0f), 0.001f)
    }

    @Test
    fun `collapsed fraction ends at the 56dp circle`() {
        assertEquals(56f, dockMorphBarWidthDp(fullWidth, 1f), 0.001f)
        assertEquals(56f, dockMorphBarHeightDp(1f), 0.001f)
    }

    @Test
    fun `halfway is midway between full width and the circle`() {
        assertEquals(208f, dockMorphBarWidthDp(fullWidth, 0.5f), 0.001f)
        assertEquals(58f, dockMorphBarHeightDp(0.5f), 0.001f)
    }

    @Test
    fun `spring overshoot past 1 shrinks slightly past the circle but never collapses`() {
        val overshot = dockMorphBarWidthDp(fullWidth, 1.12f)
        assertTrue(overshot < 56f)
        assertTrue(overshot >= 40f)
        // Absurd fractions are clamped to the same bounds.
        assertEquals(overshot, dockMorphBarWidthDp(fullWidth, 5f), 0.001f)
        assertTrue(dockMorphBarWidthDp(fullWidth, -5f) >= fullWidth)
    }

    @Test
    fun `slots fade out shortly past halfway and never return within the morph`() {
        assertEquals(1f, dockSlotsAlpha(0f), 0.001f)
        assertEquals(0.1f, dockSlotsAlpha(0.5f), 0.001f)
        assertEquals(0f, dockSlotsAlpha(0.56f), 0.001f)
        assertEquals(0f, dockSlotsAlpha(1f), 0.001f)
        assertEquals(0f, dockSlotsAlpha(2f), 0.001f)
    }

    @Test
    fun `plus arrives only in the second half of the morph`() {
        assertEquals(0f, dockPlusAlpha(0f), 0.001f)
        assertEquals(0f, dockPlusAlpha(0.45f), 0.001f)
        assertEquals(0.5f, dockPlusAlpha(0.725f), 0.001f)
        assertEquals(1f, dockPlusAlpha(1f), 0.001f)
        assertEquals(1f, dockPlusAlpha(1.5f), 0.001f)
    }
}
