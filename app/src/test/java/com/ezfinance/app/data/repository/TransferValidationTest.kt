package com.ezfinance.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TransferValidationTest {

    @Test
    fun `valid transfer passes`() {
        assertNull(
            validateTransferInput(
                amount = 2000.0, fromAccountId = "acc-a", toAccountId = "acc-b",
                date = "2026-12-12", description = "Transfer to ICICI",
            ),
        )
    }

    @Test
    fun `same source and destination is rejected`() {
        assertNotNull(
            validateTransferInput(
                amount = 2000.0, fromAccountId = "acc-a", toAccountId = "acc-a",
                date = "2026-12-12", description = "Transfer",
            ),
        )
    }

    @Test
    fun `non-positive amount and blank fields are rejected`() {
        assertNotNull(validateTransferInput(0.0, "a", "b", "2026-12-12", "x"))
        assertNotNull(validateTransferInput(100.0, "", "b", "2026-12-12", "x"))
        assertNotNull(validateTransferInput(100.0, "a", "", "2026-12-12", "x"))
        assertNotNull(validateTransferInput(100.0, "a", "b", "", "x"))
        assertEquals(
            "Amount must be greater than zero",
            validateTransferInput(0.0, "a", "b", "2026-12-12", "x"),
        )
    }
}
