package com.ezfinance.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorMessagesTest {

    @Test
    fun `strips headers and urls from supabase error text`() {
        val raw = "Could not find the table 'public.bills' in the schema cache\n" +
            "Code: PGRST205\n" +
            "URL: https://project.supabase.co/rest/v1/bills?user_id=eq.abc&select=%2A\n" +
            "Headers: {Authorization=[Bearer eyJ.secret], apikey=[sb-secret]}\n" +
            "Http Method: GET"
        val cleaned = userVisibleError(IllegalStateException(raw), "fallback")
        assertFalse(cleaned.contains("Bearer"))
        assertFalse(cleaned.contains("eyJ"))
        assertFalse(cleaned.contains("sb-secret"))
        assertFalse(cleaned.contains("user_id"))
        assertTrue(cleaned.contains("PGRST205"))
    }

    @Test
    fun `empty message falls back`() {
        assertEquals("fallback", userVisibleError(IllegalStateException(""), "fallback"))
        assertEquals("fallback", userVisibleError(null, "fallback"))
    }
}
