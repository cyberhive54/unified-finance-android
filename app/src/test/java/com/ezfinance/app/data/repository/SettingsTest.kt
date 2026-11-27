package com.ezfinance.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {

    @Test
    fun `notification kinds map to the web categories`() {
        assertEquals("expenses", categoryForKind("expense_added"))
        assertEquals("settlements", categoryForKind("settlement"))
        assertEquals("comments", categoryForKind("comment"))
        assertEquals("members", categoryForKind("member_joined"))
        assertEquals("other", categoryForKind("something_else"))
    }

    @Test
    fun `stored toggles fall back individually to defaults`() {
        val prefs = readNotificationPreferences(mapOf("comments" to false, "members" to false))
        assertTrue(prefs.expenses)
        assertTrue(prefs.settlements)
        assertFalse(prefs.comments)
        assertFalse(prefs.members)
        assertTrue(prefs.other)
    }

    @Test
    fun `password change validates current password and confirmation`() {
        assertNull(validatePasswordChange("old", "new", "new"))
        assertEquals("Enter your current password", validatePasswordChange("", "new", "new"))
        assertEquals("Enter a new password", validatePasswordChange("old", "", ""))
        assertEquals("New passwords do not match", validatePasswordChange("old", "new", "different"))
    }
}
