package com.ezfinance.app.data.munim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPullTest {

    @Test
    fun `progress reaches one at halfway and clamps beyond`() {
        assertEquals(0f, pullProgress(0f, 360f), 0.001f)
        assertEquals(0.5f, pullProgress(90f, 360f), 0.001f)
        assertEquals(1f, pullProgress(180f, 360f), 0.001f)
        assertEquals(1f, pullProgress(400f, 360f), 0.001f)
        assertEquals(0f, pullProgress(10f, 0f), 0.001f)
    }

    @Test
    fun `crossing halfway requires at least half the screen width`() {
        assertFalse(pullCrossedHalfway(179f, 360f))
        assertTrue(pullCrossedHalfway(180f, 360f))
        assertTrue(pullCrossedHalfway(300f, 360f))
    }

    @Test
    fun `thickness grows from setting to the 12dp cap at halfway`() {
        assertEquals(4f, stretchThicknessDp(4f, 0f), 0.001f)
        assertEquals(8f, stretchThicknessDp(4f, 0.5f), 0.001f)
        assertEquals(12f, stretchThicknessDp(4f, 1f), 0.001f)
        assertEquals(12f, stretchThicknessDp(4f, 2f), 0.001f)
        assertEquals(10f, stretchThicknessDp(10f, 0f), 0.001f)
        assertEquals(12f, stretchThicknessDp(10f, 1f), 0.001f)
    }

    @Test
    fun `hint stages progress from pull to halfway to release`() {
        assertEquals(0, pullHintStage(0f, 360f))
        assertEquals(1, pullHintStage(10f, 360f))
        assertEquals(2, pullHintStage(90f, 360f))
        assertEquals(3, pullHintStage(180f, 360f))
        assertEquals("Release to open Munim", pullHintText(3))
    }
}
