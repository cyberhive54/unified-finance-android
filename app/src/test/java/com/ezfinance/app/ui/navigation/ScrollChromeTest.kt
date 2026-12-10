package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollChromeTest {

    private val threshold = 24

    @Test
    fun `scrolling up hides the dock only after threshold travel`() {
        var state = ChromeScroll()
        var prev = scrollTotal(0, 0)
        // 10px steps toward the end of the list (scroll up).
        listOf(10, 20, 30).forEach { offset ->
            val total = scrollTotal(0, offset)
            state = nextChromeScroll(state, prev, total, threshold)
            prev = total
        }
        assertTrue(state.hidden)
    }

    @Test
    fun `small upward travel keeps the dock visible`() {
        val state = nextChromeScroll(ChromeScroll(), scrollTotal(0, 0), scrollTotal(0, 10), threshold)
        assertFalse(state.hidden)
    }

    @Test
    fun `any downward travel shows the dock again`() {
        val hidden = ChromeScroll(hidden = true, upwardPx = 30)
        val state = nextChromeScroll(hidden, scrollTotal(0, 100), scrollTotal(0, 90), threshold)
        assertFalse(state.hidden)
        assertEquals(0, state.upwardPx)
    }

    @Test
    fun `returning to the top always shows the dock`() {
        val hidden = ChromeScroll(hidden = true, upwardPx = 30)
        val state = nextChromeScroll(hidden, scrollTotal(1, 0), scrollTotal(0, 0), threshold)
        assertFalse(state.hidden)
    }

    @Test
    fun `no movement changes nothing`() {
        val before = ChromeScroll(hidden = true, upwardPx = 30)
        val state = nextChromeScroll(before, scrollTotal(2, 5), scrollTotal(2, 5), threshold)
        assertEquals(before, state)
    }

    @Test
    fun `item index dominates the offset`() {
        val state = nextChromeScroll(ChromeScroll(), scrollTotal(0, 1000), scrollTotal(1, 0), threshold)
        assertTrue(state.hidden)
    }
}
