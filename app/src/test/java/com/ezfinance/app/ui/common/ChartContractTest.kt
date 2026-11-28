package com.ezfinance.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartContractTest {

    @Test
    fun `deltas guard absent and tiny baselines`() {
        assertNull(percentDelta(10.0, null))
        assertNull(percentDelta(10.0, 0.0))
        assertNull(percentDelta(10.0, 0.5))
    }

    @Test
    fun `deltas round without turning a fall into positive zero`() {
        assertEquals(50, percentDelta(150.0, 100.0))
        assertEquals(-50, percentDelta(50.0, 100.0))
        assertEquals(-1, percentDelta(99.5, 100.0))
    }

    @Test
    fun `equal buckets keep exact widths and drop the remainder`() {
        val points = (0 until 30).map { ChartPoint("2026-11-${30 - it}", 1.0) }
        val buckets = equalBuckets(points, size = 7, maxBuckets = 4)
        assertEquals(4, buckets.size)
        assertTrue(buckets.all { it.points.size == 7 })
        assertEquals(28, buckets.sumOf { it.points.size })
        assertEquals("2026-11-24 – 2026-11-30", buckets.first().label)
    }

    @Test
    fun `coverage is reachable at zero and distinguishes sub one percent`() {
        assertNull(coverageLabel(0, 0))
        assertEquals("0% classified", coverageLabel(0, 100))
        assertEquals("<1% classified", coverageLabel(1, 1000))
        assertEquals("50% classified", coverageLabel(50, 100))
    }
}
