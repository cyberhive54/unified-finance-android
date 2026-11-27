package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {

    @Test
    fun `graph has exactly five unique top level routes`() {
        assertEquals(5, Routes.all.size)
        assertEquals(Routes.all.size, Routes.all.toSet().size)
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
    }

    @Test
    fun `bottom bar navigation follows one path`() {
        assertEquals(Routes.GROUPS, singlePathNavigate(Routes.OVERVIEW, Routes.GROUPS))
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.GROUPS, Routes.OVERVIEW))
        assertEquals(Routes.ACCOUNTS, singlePathNavigate(Routes.ACCOUNTS, Routes.ACCOUNTS))
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.OVERVIEW, "not-a-route"))
    }
}
