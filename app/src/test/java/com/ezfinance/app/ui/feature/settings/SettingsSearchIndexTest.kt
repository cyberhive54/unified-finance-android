package com.ezfinance.app.ui.feature.settings

import com.ezfinance.app.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {

    @Test
    fun `section title matches itself`() {
        val results = searchSettings("exchange")
        assertEquals(Routes.SETTINGS_EXCHANGE, results.first().route)
        assertEquals("Exchange rates", results.first().sectionTitle)
        assertEquals(null, results.first().itemLabel)
    }

    @Test
    fun `item matches carry their section as context`() {
        val results = searchSettings("dock material")
        assertTrue(results.isNotEmpty())
        assertEquals("Dock", results.first().sectionTitle)
        assertEquals("Dock material", results.first().itemLabel)
        assertEquals(Routes.SETTINGS_DOCK, results.first().route)
    }

    @Test
    fun `glass items surface under the dock section`() {
        val results = searchSettings("blur")
        assertTrue(results.any { it.sectionTitle == "Dock" && it.itemLabel == "Blur" })
    }

    @Test
    fun `new redesign sections are searchable`() {
        assertTrue(searchSettings("pin").any { it.route == Routes.SETTINGS_PRIVACY })
        assertTrue(searchSettings("haptics").any { it.route == Routes.SETTINGS_SOUND })
        assertTrue(searchSettings("backup").any { it.route == Routes.SETTINGS_EXPORT_BACKUP })
        assertTrue(searchSettings("edge line").any { it.route == Routes.SETTINGS_MUNIM })
        assertTrue(searchSettings("re-run").any { it.route == Routes.SETTINGS_SETUP })
        assertTrue(searchSettings("delete account").any { it.route == Routes.SETTINGS_SECURITY })
    }

    @Test
    fun `deferred sections never appear`() {
        val results = searchSettings("modules")
        assertTrue(results.none { it.sectionTitle == "Modules" })
    }

    @Test
    fun `blank query and no-match query are empty`() {
        assertTrue(searchSettings("  ").isEmpty())
        assertTrue(searchSettings("zzz-no-hit").isEmpty())
    }

    @Test
    fun `every non-deferred section route is a settings route`() {
        assertTrue(
            SETTINGS_SECTIONS.filter { !it.deferred }.all { it.route.startsWith("settings") },
        )
    }
}
