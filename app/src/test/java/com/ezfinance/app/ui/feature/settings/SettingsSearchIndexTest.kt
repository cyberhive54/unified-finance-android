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
        assertEquals("Dock & Munim edges", results.first().sectionTitle)
        assertEquals("Dock material", results.first().itemLabel)
        assertEquals(Routes.SETTINGS_DOCK, results.first().route)
    }

    @Test
    fun `glass item surfaces under the glass section`() {
        val results = searchSettings("blur")
        assertTrue(results.any { it.sectionTitle == "Glass" && it.itemLabel == "Blur" })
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
