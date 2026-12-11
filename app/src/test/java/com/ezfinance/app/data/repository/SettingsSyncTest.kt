package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.SettingsRow
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.ThemeMode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSyncTest {

    @Test
    fun `palette and mode map to and from lowercase DB values`() {
        assertEquals("forest", paletteToDb(Palette.FOREST))
        assertEquals("aurora", paletteToDb(Palette.AURORA))
        assertEquals(Palette.FROST, paletteFromDb("frost"))
        assertEquals(Palette.FOREST, paletteFromDb("bogus"))
        assertEquals(Palette.FOREST, paletteFromDb(null))
        assertEquals("dark", modeToDb(ThemeMode.DARK))
        assertEquals(ThemeMode.SYSTEM, modeFromDb("system"))
        assertEquals(ThemeMode.SYSTEM, modeFromDb(null))
    }

    @Test
    fun `DB row maps to local prefs with per-key notification defaults`() {
        val row = SettingsRow(
            userId = "user-1",
            theme = "lava",
            mode = "dark",
            amoled = true,
            defaultCurrency = "inr",
            numberLocale = "en-IN",
            dateFormat = "dmy",
            weekStart = 0,
            timezone = "Asia/Kolkata",
            notifications = JsonObject(mapOf("comments" to JsonPrimitive(false))),
        )
        val synced = syncedLocalPrefs(row)
        assertEquals(Palette.LAVA, synced.palette)
        assertEquals(ThemeMode.DARK, synced.mode)
        assertTrue(synced.amoled)
        assertEquals("INR", synced.format.defaultCurrency)
        assertEquals("en-IN", synced.format.numberLocale)
        assertEquals("dmy", synced.format.dateFormat)
        assertEquals(0, synced.format.weekStart)
        assertEquals("Asia/Kolkata", synced.format.timezone)
        assertFalse(synced.notifications.comments)
        assertTrue(synced.notifications.expenses)
    }

    @Test
    fun `notifications json round-trips through the local prefs`() {
        val prefs = NotificationPreferences(expenses = false, members = false)
        val json = notificationsJson(prefs)
        assertEquals(false, (json["expenses"] as JsonPrimitive).boolean)
        assertEquals(false, (json["members"] as JsonPrimitive).boolean)
        assertEquals(true, (json["comments"] as JsonPrimitive).boolean)
        val back = readNotificationPreferences(notificationMapFromJson(json))
        assertEquals(prefs, back)
    }

    @Test
    fun `patches carry exactly their own columns`() {
        val theme = themePatch(Palette.SPACE, ThemeMode.LIGHT, true, "2026-12-11T00:00:00Z")
        assertEquals("space", theme.theme)
        assertEquals("light", theme.mode)
        assertTrue(theme.amoled)
        val format = formatPatch(
            com.ezfinance.app.ui.common.FormatPreferences(
                defaultCurrency = "EUR",
                numberLocale = "de-DE",
                dateFormat = "ymd",
                weekStart = 0,
                timezone = "Europe/Berlin",
            ),
            "2026-12-11T00:00:00Z",
        )
        assertEquals("EUR", format.defaultCurrency)
        assertEquals("de-DE", format.numberLocale)
        assertEquals("ymd", format.dateFormat)
        assertEquals(0, format.weekStart)
        assertEquals("Europe/Berlin", format.timezone)
    }
}
