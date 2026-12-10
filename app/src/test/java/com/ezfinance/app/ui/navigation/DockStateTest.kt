package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockStateTest {

    @Test
    fun `five fixed dock slots in locked order`() {
        assertEquals(Hubs.all, listOf("dashboard", "finance", "ledger", "splitee", "inbox"))
        assertEquals(Routes.OVERVIEW, DockGraph.root(Hubs.DASHBOARD))
        assertEquals(Routes.TRANSACTIONS, DockGraph.root(Hubs.FINANCE))
        assertEquals(Routes.LEDGER, DockGraph.root(Hubs.LEDGER))
        assertEquals(Routes.GROUPS, DockGraph.root(Hubs.SPLITEE))
        assertEquals(Routes.INBOX, DockGraph.root(Hubs.INBOX))
    }

    @Test
    fun `selector pages per hub match the locked map`() {
        assertEquals(
            listOf("Overview", "Analytics", "Reports", "History"),
            DockGraph.pages[Hubs.DASHBOARD]!!.map { it.label },
        )
        assertEquals(
            listOf("Transactions", "Accounts", "Budget", "Goals"),
            DockGraph.pages[Hubs.FINANCE]!!.map { it.label },
        )
        assertEquals(
            listOf("Ledger", "Contacts", "Bills"),
            DockGraph.pages[Hubs.LEDGER]!!.map { it.label },
        )
        assertEquals(
            listOf("Groups", "Activity"),
            DockGraph.pages[Hubs.SPLITEE]!!.map { it.label },
        )
        assertEquals(listOf("Inbox"), DockGraph.pages[Hubs.INBOX]!!.map { it.label })
    }

    @Test
    fun `utility routes are in no hub page list`() {
        val allPages = DockGraph.pages.values.flatten().map { it.route }
        assertTrue(Routes.IMPORT !in allPages)
        assertTrue(Routes.EXPORT !in allPages)
        assertTrue(allPages.none { it == Routes.SETTINGS })
        assertTrue(allPages.none { it == Routes.NOTIFICATIONS })
    }

    @Test
    fun `every hub page maps back to exactly one hub`() {
        DockGraph.pages.forEach { (hub, pages) ->
            pages.forEach { page -> assertEquals(hub, DockGraph.hubFor(page.route)) }
        }
        assertEquals(Hubs.FINANCE, DockGraph.hubFor(Routes.BUDGET))
        assertEquals(Hubs.DASHBOARD, DockGraph.hubFor(Routes.HISTORY))
        assertEquals(Hubs.SPLITEE, DockGraph.hubFor(Routes.SPLITEE_ACTIVITY))
        assertEquals(Hubs.INBOX, DockGraph.hubFor(Routes.INBOX))
        assertNull(DockGraph.hubFor(Routes.SETTINGS))
        assertNull(DockGraph.hubFor(Routes.NOTIFICATIONS))
        assertNull(DockGraph.hubFor(Routes.IMPORT))
        assertNull(DockGraph.hubFor(Routes.EXPORT))
    }

    @Test
    fun `page labels and hub labels`() {
        assertEquals("Budget", DockGraph.pageLabel(Routes.BUDGET))
        assertEquals("Dashboard", DockGraph.label(Hubs.DASHBOARD))
        assertEquals("Inbox", DockGraph.label(Hubs.INBOX))
        assertNull(DockGraph.pageLabel(Routes.SETTINGS))
    }

    @Test
    fun `puck centres on middle slots and clamps inward at both edge slots`() {
        // 360dp screen: dock 336dp wide, slots (336-12-8)/5 = 63.2dp.
        val slotW = 63.2f
        val dockW = 336f
        // First slot: centred would be 7 + (63.2-74)/2 = 1.6 -> clamped to 3 (1 border + 2 inner margin).
        assertEquals(3f, dockPuckLeftDp(0, slotW, dockW), 0.001f)
        // Middle slot (index 2): purely centred, no clamp.
        assertEquals(7f + 2 * 65.2f + (63.2f - 74f) / 2f, dockPuckLeftDp(2, slotW, dockW), 0.001f)
        // Last slot: clamped so right edge keeps 2dp inner margin (maxLeft = 336-1-2-74 = 259).
        assertEquals(259f, dockPuckLeftDp(4, slotW, dockW), 0.001f)
    }

    @Test
    fun `hub roots are the first selector page`() {
        Hubs.all.forEach { hub ->
            assertEquals(DockGraph.pages[hub]!!.first().route, DockGraph.root(hub))
        }
    }
}
