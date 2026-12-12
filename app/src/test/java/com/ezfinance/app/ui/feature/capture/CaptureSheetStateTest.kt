package com.ezfinance.app.ui.feature.capture

import com.ezfinance.app.data.capture.VoiceParse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSheetStateTest {

    @Test
    fun `mode switches retain typed text and its parse`() {
        val parse = VoiceParse(amount = 640.0, merchant = "Swiggy")
        var state = CaptureSheetState(mode = CaptureMode.TYPE)
        state = state.withTypedText("swiggy 640 kharch")
        state = state.withTypedParse(parse)
        state = state.withMode(CaptureMode.SPEAK).withMode(CaptureMode.SCAN).withMode(CaptureMode.TYPE)
        assertEquals("swiggy 640 kharch", state.typedText)
        assertEquals(parse, state.typedParse)
        assertEquals(parse, state.activeParse)
    }

    @Test
    fun `voice final sets transcript parse and confidence`() {
        val parse = VoiceParse(amount = 500.0, merchant = "Cafe", categoryHint = "Food")
        val state = CaptureSheetState(mode = CaptureMode.SPEAK).withVoiceFinal("cafe 500", parse)
        assertEquals("cafe 500", state.transcript)
        assertEquals(parse, state.voiceParse)
        assertEquals(85, state.confidencePct)
    }

    @Test
    fun `complex typed intent is flagged before parsing`() {
        val complex = CaptureSheetState().withTypedText("delete the swiggy transaction")
        assertTrue(complex.complex)
        val simple = CaptureSheetState().withTypedText("swiggy 640 kharch kiye")
        assertTrue(!simple.complex)
        assertNull(CaptureSheetState().activeParse)
    }
}
