package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureConfidenceTest {

    @Test
    fun `voice confidence scores field completeness`() {
        assertEquals(10, voiceConfidencePct(VoiceParse(amount = null, amountMissing = true)))
        assertEquals(50, voiceConfidencePct(VoiceParse(amount = 640.0)))
        assertEquals(70, voiceConfidencePct(VoiceParse(amount = 640.0, merchant = "Swiggy")))
        assertEquals(85, voiceConfidencePct(VoiceParse(amount = 640.0, merchant = "Swiggy", categoryHint = "Food")))
        assertEquals(
            99,
            voiceConfidencePct(VoiceParse(amount = 640.0, merchant = "Swiggy", categoryHint = "Food", contactName = "Rahul")),
        )
    }

    @Test
    fun `voice confidence penalizes ambiguous split targets`() {
        val ambiguous = VoiceParse(amount = 500.0, merchant = "Cafe", categoryHint = "Food", isSplit = true, needsGroupPick = true)
        // 50 + 20 merchant + 15 category - 15 ambiguous = 70
        assertEquals(70, voiceConfidencePct(ambiguous))
    }

    @Test
    fun `scan confidence uses template fields and caps low-yield ocr`() {
        assertEquals(
            95,
            scanConfidencePct(amountPresent = true, directionKnown = true, merchantPresent = true, datePresent = true, ocrTextLength = 400),
        )
        assertEquals(
            65,
            scanConfidencePct(amountPresent = true, directionKnown = true, merchantPresent = false, datePresent = false, ocrTextLength = 400),
        )
        assertEquals(
            60,
            scanConfidencePct(amountPresent = true, directionKnown = true, merchantPresent = true, datePresent = true, ocrTextLength = 12),
        )
    }

    @Test
    fun `tier derivation and sms tier mapping`() {
        assertEquals("high", tierForPct(95))
        assertEquals("high", tierForPct(90))
        assertEquals("medium", tierForPct(89))
        assertEquals("medium", tierForPct(75))
        assertEquals("low", tierForPct(74))
        assertEquals(90, confidencePctForTier("high"))
        assertEquals(70, confidencePctForTier("medium"))
        assertEquals(50, confidencePctForTier("low"))
        assertEquals(85, confidencePctForTier("85"))
    }

    @Test
    fun `wording ladder flips labels at the 95 90 and 75 bands`() {
        val at95 = captureActionLabels(95, "expense", "Send text to Munim")
        assertEquals("Add expense", at95.primary)
        assertEquals("Send text to Munim instead", at95.secondary)
        assertFalse(at95.escalationIsPrimary)

        val at94 = captureActionLabels(94, "expense", "Send text to Munim")
        assertEquals("Add expense", at94.primary)
        assertEquals("Send text to Munim to check", at94.secondary)

        val at89 = captureActionLabels(89, "transaction", "Send transcript to Munim")
        assertEquals("Send transcript to Munim to check", at89.primary)
        assertEquals("Add anyway", at89.secondary)
        assertTrue(at89.escalationIsPrimary)

        val at75 = captureActionLabels(75, "entry", "Send image to Munim")
        assertEquals("Send image to Munim to check", at75.primary)
        assertEquals("Add anyway", at75.secondary)

        val at74 = captureActionLabels(74, "expense", "Send image to Munim")
        assertEquals("Send image to Munim to fix this", at74.primary)
        assertEquals("Enter manually", at74.secondary)
        assertTrue(at74.escalationIsPrimary)
    }

    @Test
    fun `complex intents are detected for munim escalation`() {
        assertTrue(isComplexCaptureIntent("delete the swiggy transaction"))
        assertTrue(isComplexCaptureIntent("how much did I spend on food"))
        assertTrue(isComplexCaptureIntent("show my balance summary"))
        assertTrue(isComplexCaptureIntent("search for rent payments"))
        assertFalse(isComplexCaptureIntent("swiggy 640 kharch kiye"))
        assertFalse(isComplexCaptureIntent("kal 500 sabzi par"))
        assertFalse(isComplexCaptureIntent("split 2400 dinner with rahul"))
    }
}
