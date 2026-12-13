package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {

    @Test
    fun `graph has five hub roots plus settings and notifications`() {
        assertEquals(16, Routes.all.size)
        assertEquals(Routes.all.size, Routes.all.toSet().size)
        assertEquals(4, Routes.bottomTabs.size)
        assertTrue(Routes.SETTINGS in Routes.all)
        assertTrue(Routes.NOTIFICATIONS in Routes.all)
        assertTrue(Routes.HISTORY in Routes.all)
        assertTrue(Routes.SPLITEE_ACTIVITY in Routes.all)
        assertTrue(Routes.INBOX in Routes.all)
        assertTrue(Routes.all.all { Routes.label(it).isNotBlank() })
    }

    @Test
    fun `bottom tabs are the four hub roots (centre plus is an action, inbox is header)`() {
        assertEquals(
            listOf(Routes.OVERVIEW, Routes.TRANSACTIONS, Routes.LEDGER, Routes.GROUPS),
            Routes.bottomTabs,
        )
        assertTrue(Routes.SETTINGS !in Routes.bottomTabs)
        assertTrue(Routes.INBOX !in Routes.bottomTabs)
    }

    @Test
    fun `tab index and route at round trip`() {
        Routes.all.forEachIndexed { index, route ->
            assertEquals(index, tabIndex(route))
            assertEquals(route, routeAt(index))
        }
    }

    @Test
    fun `unknown routes fall back to overview`() {
        assertEquals(0, tabIndex("unknown"))
        assertEquals(Routes.OVERVIEW, routeAt(99))
        assertEquals(Routes.OVERVIEW, routeAt(-1))
    }

    @Test
    fun `labels for new routes`() {
        assertEquals("Inbox", Routes.label(Routes.INBOX))
        assertEquals("Notifications", Routes.label(Routes.NOTIFICATIONS))
        assertEquals("History", Routes.label(Routes.HISTORY))
        assertEquals("Activity", Routes.label(Routes.SPLITEE_ACTIVITY))
    }

    @Test
    fun `import is a utility route reachable from module actions only`() {
        assertEquals("Import", Routes.label(Routes.IMPORT))
        assertEquals("Export", Routes.label(Routes.EXPORT))
        assertFalse(Routes.IMPORT in Routes.all)
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.OVERVIEW, Routes.IMPORT))
    }

    @Test
    fun `single path navigation stays inside the graph`() {
        assertEquals(Routes.ACCOUNTS, singlePathNavigate(Routes.OVERVIEW, Routes.ACCOUNTS))
        assertEquals(Routes.INBOX, singlePathNavigate(Routes.OVERVIEW, Routes.INBOX))
        assertEquals(Routes.ACCOUNTS, singlePathNavigate(Routes.ACCOUNTS, Routes.ACCOUNTS))
        assertEquals(Routes.BUDGET, singlePathNavigate(Routes.BUDGET, "not-a-route"))
    }

    @Test
    fun `settings subroutes are settings routes with labels`() {
        assertTrue(isSettingsRoute(Routes.SETTINGS))
        assertTrue(isSettingsRoute(Routes.SETTINGS_PROFILE))
        assertTrue(isSettingsRoute(Routes.SETTINGS_EXCHANGE))
        assertFalse(isSettingsRoute(Routes.OVERVIEW))
        assertFalse(isSettingsRoute("settingsx"))
        assertEquals("Profile", Routes.label(Routes.SETTINGS_PROFILE))
        assertEquals("Exchange rates", Routes.label(Routes.SETTINGS_EXCHANGE))
        assertEquals("Dock", Routes.label(Routes.SETTINGS_DOCK))
        assertEquals("Privacy & Lock", Routes.label(Routes.SETTINGS_PRIVACY))
        assertEquals("Sound & Haptics", Routes.label(Routes.SETTINGS_SOUND))
        assertEquals("Export & Backup", Routes.label(Routes.SETTINGS_EXPORT_BACKUP))
        assertTrue(isSettingsRoute(Routes.SETTINGS_PRIVACY))
        assertTrue(isSettingsRoute(Routes.SETTINGS_IMPORT))
        // Subroutes live under the settings root but stay out of the hub graph.
        assertEquals(16, Routes.all.size)
        assertEquals(
            Routes.SETTINGS_FORMATTING,
            singlePathNavigate(Routes.SETTINGS, Routes.SETTINGS_FORMATTING),
        )
    }

    @Test
    fun `every overview card is navigable or explicitly informational`() {
        val cards = com.ezfinance.app.ui.feature.overview.OverviewCards
        assertTrue(cards.navigableRoutes.isNotEmpty())
        assertEquals(cards.navigableRoutes.size, cards.navigableRoutes.toSet().size)
        assertTrue(cards.navigableRoutes.all { it in Routes.all })
        assertTrue(cards.informational.all { it.isNotBlank() })
        assertTrue(Routes.BUDGET in cards.navigableRoutes)
        assertTrue(Routes.LEDGER in cards.navigableRoutes)
    }
}
