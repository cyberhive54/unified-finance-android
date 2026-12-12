package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanEnhanceTest {

    @Test
    fun `parses plain json fields`() {
        val result = parseScanEnhanceJson(
            """{"merchant":"Swiggy","amount":640,"direction":"debit","date":"2026-12-05","categoryHint":"Food"}""",
        )
        assertEquals("Swiggy", result?.merchant)
        assertEquals(640.0, result?.amount)
        assertEquals("debit", result?.direction)
        assertEquals("2026-12-05", result?.dateIso)
        assertEquals("Food", result?.categoryHint)
    }

    @Test
    fun `tolerates fences and prose and nulls`() {
        val result = parseScanEnhanceJson(
            "Here is the JSON:\n```json\n{\"merchant\":null,\"amount\":\"250.50\",\"direction\":\"credit\",\"date\":\"05/12/2026\"}\n```\nDone.",
        )
        assertNull(result?.merchant)
        assertEquals(250.5, result?.amount)
        assertEquals("credit", result?.direction)
        assertNull(result?.dateIso)
    }

    @Test
    fun `returns null when no json object is present`() {
        assertNull(parseScanEnhanceJson("I cannot read this image."))
        assertTrue(parseScanEnhanceJson("""{}""") != null)
    }
}
