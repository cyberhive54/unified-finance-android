package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickActionTilesTest {

    @Test
    fun `eight tiles in locked menu order`() {
        assertEquals(
            listOf("I spent", "I earned", "Split a bill", "Settle up", "I sent", "I received", "Transfer", "Goal"),
            QuickActionTile.entries.map { it.title },
        )
    }

    @Test
    fun `seeded tiles prefill the input box`() {
        assertEquals("split ", QuickActionTile.SPLIT.seed)
        assertEquals("settled ", QuickActionTile.SETTLE.seed)
        assertEquals("transfer ", QuickActionTile.TRANSFER.seed)
        assertEquals("bike fund me ", QuickActionTile.GOAL.seed)
        assertEquals("", QuickActionTile.SPENT.seed)
        assertEquals("", QuickActionTile.EARNED.seed)
        assertEquals("", QuickActionTile.SENT.seed)
        assertEquals("", QuickActionTile.RECEIVED.seed)
    }

    @Test
    fun `bias tiles pin kind and segment on the main card`() {
        assertEquals(TileBias(CaptureKind.EXPENSE, "out"), tileBias(QuickActionTile.SPENT))
        assertEquals(TileBias(CaptureKind.INCOME, "in"), tileBias(QuickActionTile.EARNED))
        assertEquals(TileBias(CaptureKind.LEDGER, "gave"), tileBias(QuickActionTile.SENT))
        assertEquals(TileBias(CaptureKind.LEDGER, "got"), tileBias(QuickActionTile.RECEIVED))
        assertNull(tileBias(QuickActionTile.SPLIT))
        assertNull(tileBias(QuickActionTile.SETTLE))
        assertNull(tileBias(QuickActionTile.TRANSFER))
        assertNull(tileBias(QuickActionTile.GOAL))
    }

    @Test
    fun `manage strip has the four module cards in order`() {
        assertEquals(
            listOf(ManageKind.CATEGORIES, ManageKind.PRIORITIES, ManageKind.BUDGETS, ManageKind.GOALS),
            ManageKind.entries.toList(),
        )
    }
}
