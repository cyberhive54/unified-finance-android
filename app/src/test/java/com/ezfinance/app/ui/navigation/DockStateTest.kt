package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockStateTest {

    @Test
    fun `five hubs own the agreed pages and module roots`() {
        assertEquals(Hubs.all, listOf("dashboard", "finance", "ledger", "splitee", "settings"))
        assertEquals(Routes.OVERVIEW, DockGraph.root(Hubs.DASHBOARD))
        assertEquals(Routes.TRANSACTIONS, DockGraph.root(Hubs.FINANCE))
        assertEquals(Routes.LEDGER, DockGraph.root(Hubs.LEDGER))
        assertEquals(Routes.GROUPS, DockGraph.root(Hubs.SPLITEE))
        assertTrue(DockGraph.pages[Hubs.SETTINGS]!!.isEmpty())
        assertEquals(
            listOf("Transactions", "Accounts", "Budget", "Goals", "Import CSV", "Export ZIP"),
            DockGraph.pages[Hubs.FINANCE]!!.map { it.label },
        )
        assertTrue(DockGraph.pages[Hubs.LEDGER]!!.any { it.route == Routes.BILLS })
    }

    @Test
    fun `every module route maps back to exactly one hub`() {
        Hubs.all.filter { it != Hubs.SETTINGS }.forEach { hub ->
            DockGraph.pages[hub]!!.forEach { page ->
                // Utility routes are intentionally shared between hubs.
                if (page.route == Routes.IMPORT) return@forEach
                assertEquals(hub, DockGraph.hubFor(page.route))
            }
        }
        assertEquals(Hubs.FINANCE, DockGraph.hubFor(Routes.BUDGET))
        assertEquals(Hubs.DASHBOARD, DockGraph.hubFor(Routes.REPORTS))
        assertEquals(Hubs.SPLITEE, DockGraph.hubFor(Routes.GROUPS))
        assertNull(DockGraph.hubFor(Routes.SETTINGS))
        assertNull(DockGraph.hubFor(Routes.IMPORT))
    }

    @Test
    fun `page labels and back eligibility follow the module root`() {
        assertEquals("Budget", DockGraph.pageLabel(Routes.BUDGET))
        assertEquals("Dashboard", DockGraph.label(Hubs.DASHBOARD))
        assertFalse(DockGraph.canGoBack(Routes.TRANSACTIONS, Hubs.FINANCE))
        assertTrue(DockGraph.canGoBack(Routes.BUDGET, Hubs.FINANCE))
        assertTrue(DockGraph.canGoBack(Routes.REPORTS, Hubs.DASHBOARD))
    }

    @Test
    fun `tap state machine stretches then toggles the panel`() {
        val collapsed = DockUiState()
        val stretched = dockTap(collapsed, Hubs.FINANCE)
        assertEquals(Hubs.FINANCE, stretched.selectedHub)
        assertFalse(stretched.panelOpen)

        val open = dockTap(stretched, Hubs.FINANCE)
        assertTrue(open.panelOpen)
        assertFalse(dockTap(open, Hubs.FINANCE).panelOpen)

        val switched = dockTap(open, Hubs.LEDGER)
        assertEquals(Hubs.LEDGER, switched.selectedHub)
        assertFalse(switched.panelOpen)

        assertEquals(DockUiState(Hubs.SETTINGS), dockTap(switched, Hubs.SETTINGS))
    }
}
