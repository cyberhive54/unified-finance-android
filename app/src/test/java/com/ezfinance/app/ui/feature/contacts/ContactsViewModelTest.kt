package com.ezfinance.app.ui.feature.contacts

import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.common.TrendPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ContactsViewModelTest {

    @Test
    fun `highlight segments split on the first case-insensitive match`() {
        assertEquals(
            listOf("Ranj" to true, "heya" to false),
            highlightSegments("Ranjheya", "ranj"),
        )
        assertEquals(listOf("Ranjheya" to false), highlightSegments("Ranjheya", ""))
        assertEquals(listOf("Ranjheya" to false), highlightSegments("Ranjheya", "zzz"))
    }

    @Test
    fun `three view modes and nine sorts are exposed`() {
        assertEquals(listOf("card", "list", "grid"), ContactView.entries.map { it.key })
        assertEquals(9, ContactSort.entries.size)
        assertEquals("Sort: name-asc", sortLabel("name-asc"))
    }

    @Test
    fun `six month contact trend ends at the anchor and uses USD snapshots`() {
        val entries = listOf(
            entry("1", 100.0, "in", "2026-11-10", fx = 0.9).copy(currency = "EUR"),
            entry("2", 40.0, "out", "2026-11-20"),
            entry("3", 25.0, "in", "2026-10-05"),
            entry("4", 999.0, "in", "2026-01-01"),
        )
        val trend = contactTrend(entries, "c1", LocalDate.parse("2026-11-15"))
        assertEquals(6, trend.size)
        assertEquals("Jun", trend.first().label)
        assertEquals("Nov", trend.last().label)
        assertEquals(90.0, trend.last().income, 1e-9)
        assertEquals(40.0, trend.last().expenses, 1e-9)
        assertEquals(25.0, trend[4].income, 1e-9)
        trend.forEach { point -> assertTrue(point.label.isNotBlank()) }
    }

    @Test
    fun `avatar initial never uses an emoji or icon fallback`() {
        assertEquals("R", avatarInitial(ContactRow("c1", "user-1", "Ranjheya").name))
        assertEquals("?", avatarInitial(ContactRow("c1", "user-1", "").name))
        assertEquals("Z", avatarInitial(ContactRow("c1", "user-1", " Zain ").name))
    }
}

private fun entry(id: String, amount: Double, direction: String, date: String, fx: Double = 1.0) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = "ledger",
    contactId = "c1",
    currency = "USD",
    fxRateToUsd = fx,
    date = date,
)
