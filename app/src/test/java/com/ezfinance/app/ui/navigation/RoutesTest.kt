package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {

    @Test
    fun `graph has five dock slots and seven hub-only module pages`() {
        assertEquals(12, Routes.all.size)
        assertEquals(Routes.all.size, Routes.all.toSet().size)
        assertEquals(5, Routes.bottomTabs.size)
        assertEquals(7, Routes.menuTabs.size)
        assertTrue(Routes.bottomTabs.none { isMenuRoute(it) })
        assertTrue(Routes.menuTabs.all { isMenuRoute(it) })
        assertTrue(Routes.all.all { Routes.label(it).isNotBlank() })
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
        assertFalse(isMenuRoute("unknown"))
    }

    @Test
    fun `menu routes are reachable and follow one path`() {
        Routes.menuTabs.forEach { route ->
            assertEquals(route, singlePathNavigate(Routes.OVERVIEW, route))
        }
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.BUDGET, Routes.OVERVIEW))
        assertEquals(Routes.ACCOUNTS, singlePathNavigate(Routes.ACCOUNTS, Routes.ACCOUNTS))
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.OVERVIEW, "not-a-route"))
    }

    @Test
    fun `import is a utility route reachable from module actions only`() {
        assertEquals("Import", Routes.label(Routes.IMPORT))
        assertEquals("Export", Routes.label(Routes.EXPORT))
        assertFalse(Routes.IMPORT in Routes.all)
        assertFalse(isMenuRoute(Routes.IMPORT))
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.OVERVIEW, Routes.IMPORT))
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
