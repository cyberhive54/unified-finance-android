package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ScanParserTest {

    @Test
    fun `UPI success screen parses hero amount merchant ref and date`() {
        val lines = listOf(
            "Payment Successful",
            "Paid to SWIGGY",
            "₹640.00",
            "11 Dec 2026, 9:41 PM",
            "UPI Ref No: 612345678901",
            "Debited from HDFC Bank ··4821",
        )
        val result = parseScan(lines)
        assertNotNull(result)
        assertEquals(ScanKind.UPI, result!!.kind)
        assertEquals(640.0, result.parsed.amount, 0.0)
        assertEquals("SWIGGY", result.parsed.merchant)
        assertEquals("debit", result.parsed.direction)
        assertEquals("612345678901", result.parsed.ref)
        assertEquals("2026-12-11", result.dateIso)
        assertEquals("high", result.parsed.confidence)
    }

    @Test
    fun `receipt prefers the total line over smaller amounts`() {
        val lines = listOf(
            "CORNER CAFE",
            "Cold coffee 180",
            "Sandwich 220",
            "GST 5% 20",
            "Total Rs.420.00",
            "Cash tendered Rs.500.00",
            "12/12/2026",
        )
        val result = parseScan(lines)
        assertNotNull(result)
        assertEquals(ScanKind.RECEIPT, result!!.kind)
        assertEquals(420.0, result.parsed.amount, 0.0)
        assertEquals("CORNER CAFE", result.parsed.merchant)
        assertEquals("2026-12-12", result.dateIso)
    }

    @Test
    fun `generic screenshot falls back to largest amount`() {
        val lines = listOf("You paid Rs.250 at the counter", "Balance Rs.9,100.00")
        val result = parseScan(lines)
        assertNotNull(result)
        assertEquals(9100.0, result!!.parsed.amount, 0.0)
    }

    @Test
    fun `OTP screenshot is rejected`() {
        val result = parseScan(listOf("Your OTP is 482913", "Do not share this code"))
        assertNull(result)
    }

    @Test
    fun `image without any amount returns null`() {
        val result = parseScan(listOf("Thank you for visiting", "Please come again"))
        assertNull(result)
    }

    @Test
    fun `UPI received screen routes credit direction`() {
        val lines = listOf(
            "Payment Received",
            "From RAHUL SHARMA",
            "₹2,500.00",
            "UPI Ref: 998877665544",
        )
        val result = parseScan(lines)
        assertNotNull(result)
        assertEquals("credit", result!!.parsed.direction)
        assertEquals(2500.0, result.parsed.amount, 0.0)
    }
}
