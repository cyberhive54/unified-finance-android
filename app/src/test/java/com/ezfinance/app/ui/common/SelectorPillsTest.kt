package com.ezfinance.app.ui.common

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SelectorPillsTest {

    @Test
    fun `puck offset starts at padding for the first segment`() {
        assertEquals(4.dp, segmentOffsetDp(0, segmentWidth = 100.dp, padding = 4.dp))
    }

    @Test
    fun `puck offset advances by whole segment widths`() {
        assertEquals(104.dp, segmentOffsetDp(1, segmentWidth = 100.dp, padding = 4.dp))
        assertEquals(204.dp, segmentOffsetDp(2, segmentWidth = 100.dp, padding = 4.dp))
    }

    @Test
    fun `negative index clamps to the first segment instead of sliding off-container`() {
        assertEquals(4.dp, segmentOffsetDp(-1, segmentWidth = 100.dp, padding = 4.dp))
    }

    @Test
    fun `zero-width segment keeps the puck at padding before first layout`() {
        assertEquals(4.dp, segmentOffsetDp(2, segmentWidth = 0.dp, padding = 4.dp))
    }
}
