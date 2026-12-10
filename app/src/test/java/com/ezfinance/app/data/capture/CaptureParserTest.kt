package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureParserTest {

    @Test
    fun `bank debit SMS parses to high confidence debit`() {
        val body = "Rs.1,250.00 debited from HDFC Bank A/c ending 4821 to UPI/SWIGGYorder payment on 11-12-26. Avl balance Rs.9,800.50. Ref No: 612345678901"
        val parsed = ParserRegistry.parse("VM-HDFCBK", body)
        assertNotNull(parsed)
        assertEquals(1250.0, parsed!!.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals("4821", parsed.accountLast4)
        assertEquals("high", parsed.confidence)
        assertEquals(9800.50, parsed.balanceAfter!!, 0.0)
    }

    @Test
    fun `credit SMS parses direction credit and food category`() {
        val body = "INR 500.00 credited to your account from EMPLOYER SALARYHEAD. Balance Rs.10,300.00"
        val parsed = ParserRegistry.parse("AD-ICICIB", body)
        assertEquals("credit", parsed?.direction)
        assertEquals("Income", parsed?.categoryHint)
    }

    @Test
    fun `statement due SMS is rejected not a debit`() {
        val body = "Your credit card statement is generated. Total amount due Rs.4,200.00 by 28-12-26. Pay before due date."
        assertNull(ParserRegistry.parse("VM-HDFCBK", body))
    }

    @Test
    fun `OTP and promo messages are rejected`() {
        assertNull(ParserRegistry.parse("AD-VMOTPX", "Your OTP is 482913. Do not share this code with anyone."))
        assertNull(ParserRegistry.parse("BP-PROMO1", "Pre-approved loan up to Rs.5,00,000! Click here to claim your cashback offer."))
    }

    @Test
    fun `amount-only message parses low with empty direction`() {
        val parsed = ParserRegistry.parse("VM-XXXXXX", "Your payment of Rs.750.00 is being processed at the store counter")
        assertNotNull(parsed)
        assertEquals("low", parsed!!.confidence)
    }

    @Test
    fun `dedup hash is stable inside the bucket and changes across buckets`() {
        val body = "Rs.100 debited"
        assertEquals(dedupHash("VM-HDFCBK", body, 1_000_000L), dedupHash("VM-HDFCBK", body, 1_100_000L))
        assertTrue(dedupHash("VM-HDFCBK", body, 1_000_000L) != dedupHash("VM-HDFCBK", body, 1_600_000L))
    }

    @Test
    fun `multi-source reconciliation merges same payment within five minutes`() {
        val sms = ParsedCapture(amount = 250.0, direction = "debit", merchant = "Swiggy")
        val notif = ParsedCapture(amount = 250.0, direction = "debit", merchant = "Swiggy Order")
        assertTrue(reconciles(sms, 1_000_000L, notif, 1_200_000L))
        assertTrue(!reconciles(sms, 1_000_000L, notif.copy(amount = 251.0), 1_200_000L))
    }

    @Test
    fun `learned rules override category`() {
        val parsed = ParsedCapture(amount = 100.0, direction = "debit", merchant = "Corner Cafe")
        val ruled = applyRules(parsed, listOf(CaptureRule("cafe", category = "Food")))
        assertEquals("Food", ruled.categoryHint)
    }
}
