package com.ezfinance.app.ui.feature.ledger

import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.LedgerFilter
import com.ezfinance.app.data.repository.LedgerItem
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerKpis
import com.ezfinance.app.data.repository.LedgerSnapshot
import com.ezfinance.app.ui.common.DatePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"

private fun item(id: String, amount: Double = 10.0, direction: String = "out", date: String = TODAY) = LedgerItem(
    row = TransactionRow(
        id = id,
        userId = "user-1",
        amount = amount,
        direction = direction,
        source = "ledger",
        currency = "USD",
        date = date,
    ),
    contactName = "Ranjheya",
    running = 100.0,
    hasBill = id == "b2",
)

private val snapshot = LedgerSnapshot(
    items = listOf(item("b1", 50.0, "in"), item("b2", 20.0), item("b3", 10.0, "in", "2026-11-01")),
    kpis = LedgerKpis(mapOf("USD" to 60.0), mapOf("USD" to 20.0), mapOf("USD" to 40.0), 3),
    contacts = emptyList(),
)

class LedgerViewModelTest {

    @Test
    fun `quick add preselects the direction`() {
        val gave = LedgerUiState().let { quickAdd(it, "in") }
        val got = LedgerUiState().let { quickAdd(it, "out") }
        assertEquals("in", gave.direction)
        assertEquals("out", got.direction)
        assertTrue(gave.drawer is LedgerDrawer.Entry)
    }

    @Test
    fun `visible items apply the filter and pagination keeps order`() {
        assertEquals(3, visibleItems(snapshot, LedgerUiState(), TODAY).size)
        val inOnly = visibleItems(snapshot, LedgerUiState(type = "in"), TODAY)
        assertEquals(listOf("b1", "b3"), inOnly.map { it.row.id })
        val paged = pageOf(visibleItems(snapshot, LedgerUiState(), TODAY), page = 1, pageSize = 2)
        assertEquals(listOf("b3"), paged.map { it.row.id })
    }

    @Test
    fun `incomplete custom range yields no rows`() {
        val state = LedgerUiState(preset = DatePreset.CUSTOM, customFrom = "2026-11-20")
        assertTrue(visibleItems(snapshot, state, TODAY).isEmpty())
    }

    @Test
    fun `selection toggles without duplicates`() {
        val once = toggleSelection(emptySet(), "b1")
        assertTrue("b1" in once)
        assertFalse("b2" in once)
        assertTrue(toggleSelection(once, "b1").isEmpty())
    }

    @Test
    fun `form validation and KPI copy are explicit`() {
        assertNull(validateForm(LedgerUiState(amount = "25", direction = "in", date = TODAY)))
        assertTrue(validateForm(LedgerUiState(amount = "0", direction = "in", date = TODAY))!!.contains("greater"))
        assertTrue(validateForm(LedgerUiState(amount = "25", direction = "in", date = ""))!!.contains("date"))
        assertEquals("USD 60.00", kpiText(snapshot.kpis.owed))
        assertEquals("—", kpiText(emptyMap()))
    }

    @Test
    fun `edit input preserves direction and contact`() {
        val input = formInput(LedgerUiState(amount = "25", direction = "out", contactId = "c1", date = TODAY, description = "Paid"))
        assertEquals(25.0, input.amount, 1e-9)
        assertEquals("out", input.direction)
        assertEquals("c1", input.contactId)
    }
}
