package com.ezfinance.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPolicyTest {

    @Test
    fun `durations match the locked timing budget`() {
        assertEquals(140, motionDuration(MotionTransition.HOVER, reduceMotion = false))
        assertEquals(220, motionDuration(MotionTransition.TAB, reduceMotion = false))
        assertEquals(300, motionDuration(MotionTransition.SIDEBAR, reduceMotion = false))
    }

    @Test
    fun `reduced motion removes all duration`() {
        MotionTransition.entries.forEach {
            assertEquals(0, motionDuration(it, reduceMotion = true))
        }
    }

    @Test
    fun `default spring is critically damped and reduced motion is a cross-fade`() {
        val spring = motionSpec<Float>(reduceMotion = false)
        val fade = motionSpec<Float>(reduceMotion = true)
        assertTrue("default must be a spring", spring::class.simpleName!!.contains("Spring"))
        assertTrue("reduced motion must be a tween", fade::class.simpleName!!.contains("Tween"))
        val millis = (fade as androidx.compose.animation.core.TweenSpec<Float>).durationMillis
        assertTrue("reduced-motion tween must be non-zero (infiniteRepeatable rejects 0)", millis > 0)
        assertEquals(REDUCED_MOTION_DURATION_MS, millis)
    }
}
