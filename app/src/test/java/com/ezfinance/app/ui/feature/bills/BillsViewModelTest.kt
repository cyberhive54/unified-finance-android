package com.ezfinance.app.ui.feature.bills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillsViewModelTest {

    @Test
    fun `bill form requires a safe image and a positive amount`() {
        assertNull(validateBillForm(BillsUiState(imageUrl = "https://res.cloudinary.com/demo/bill.png", amount = "120")))
        assertTrue(validateBillForm(BillsUiState(imageUrl = "", amount = "120"))!!.contains("image"))
        assertTrue(validateBillForm(BillsUiState(imageUrl = "http://res.cloudinary.com/demo/bill.png", amount = "120"))!!.contains("https"))
        assertTrue(validateBillForm(BillsUiState(imageUrl = "https://res.cloudinary.com/demo/bill.png", amount = "abc"))!!.contains("number"))
        assertTrue(validateBillForm(BillsUiState(imageUrl = "https://res.cloudinary.com/demo/bill.png", amount = "0"))!!.contains("greater"))
    }

    @Test
    fun `viewer only accepts https urls from a trusted host pattern`() {
        assertTrue(safeViewerUrl("https://res.cloudinary.com/demo/image/upload/bill.png"))
        assertFalse(safeViewerUrl("http://res.cloudinary.com/demo/image/upload/bill.png"))
        assertFalse(safeViewerUrl(""))
        assertFalse(safeViewerUrl("https://example.com/bill.png"))
    }

    @Test
    fun `bill row copy never truncates metadata`() {
        val row = billRow("INV-2026-1", "2026-11-01", "120.00", "Ranjheya")
        assertEquals("INV-2026-1 · 2026-11-01", row.first)
        assertEquals("120.00 · Ranjheya", row.second)
    }
}
