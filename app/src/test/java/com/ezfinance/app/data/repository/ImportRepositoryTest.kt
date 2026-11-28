package com.ezfinance.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"

class ImportRepositoryTest {

    @Test
    fun `csv parser strips BOM honours quotes and detects semicolons`() {
        val data = parseCsv("\uFEFFDate;Description\r\n2026-11-01;\"Coffee, \"\"large\"\"\"\r\n")
        assertEquals(';', data.delimiter)
        assertEquals(listOf("Date", "Description"), data.headers)
        assertEquals("2026-11-01", data.rows.first()["Date"])
        assertEquals("Coffee, \"large\"", data.rows.first()["Description"])
    }

    @Test
    fun `parser deduplicates headers and caps rows at five hundred`() {
        val data = parseCsv("a,a,date\n1,2,3\n".repeat(501).replaceFirst("a,a,date", "a,a,date\n"))
        assertEquals(listOf("a", "a 2", "date"), data.headers)
        assertTrue(data.truncated)
        assertEquals(500, data.rows.size)
    }

    @Test
    fun `file validation rejects wrong extension and oversize`() {
        assertNull(validateCsvFile("rows.csv", 1024))
        assertTrue(validateCsvFile("rows.txt", 1024)!!.contains("csv"))
        assertTrue(validateCsvFile("rows.csv", 6L * 1024 * 1024)!!.contains("large"))
    }

    @Test
    fun `mapping validates the required fields per source`() {
        val headers = listOf("Date", "Type", "Amount", "Description", "Account")
        val personal = autoMapHeaders(headers, "personal")
        assertEquals(0, personal["date"])
        assertEquals(2, personal["amount"])
        assertNull(validateMapping(personal, "personal"))
        assertTrue(validateMapping(mapOf("date" to 0), "personal")!!.contains("required"))

        val ledgerHeaders = listOf("Contact", "Date", "You Gave")
        val ledger = autoMapHeaders(ledgerHeaders, "ledger")
        assertEquals(0, ledger["contact_name"])
        assertEquals(2, ledger["you_give"])
        assertNull(validateMapping(ledger, "ledger"))
        assertTrue(validateMapping(mapOf("date" to 1), "ledger")!!.contains("required"))
    }

    @Test
    fun `date amount and type normalisation match web rules`() {
        assertEquals("2026-11-28", normalizeDate("28/11/2026", TODAY))
        assertEquals("2026-11-28", normalizeDate("2026-11-28", TODAY))
        assertNull(normalizeDate("2026-11-29", TODAY))
        assertNull(normalizeDate("31/02/2026", TODAY))
        assertEquals(1234.56, parseAmount("₹1,234.56")!!, 1e-9)
        assertNull(parseAmount("12.345"))
        assertNull(parseAmount("-5"))
        assertEquals("income", normalizeType("Credit"))
        assertEquals("expense", normalizeType("debit"))
        assertEquals("transfer", normalizeType("Bank transfer"))
    }

    @Test
    fun `import plans are create only and ledger direction is canonical`() {
        val personal = buildPersonalPlan(
            listOf(
                ImportCandidate(
                    date = "2026-11-01", amount = 100.0, type = "income", description = "Salary",
                    accountId = "a1", categoryId = null, goalName = null, goalAmount = null,
                ),
            ),
        )
        assertEquals(1, personal.size)
        assertEquals("income", personal.first().direction)

        val ledger = buildLedgerPlan(
            listOf(LedgerCandidate(contactName = "Ranjheya", gave = 50.0, got = 0.0, date = "2026-11-02", description = "Gave")),
            contacts = mapOf("ranjheya" to "c1"),
            today = TODAY,
        )
        assertEquals("in", ledger.first().direction)
        assertEquals(50.0, ledger.first().amount, 1e-9)
        assertTrue(ledger.first().createOnly)
        assertFalse(ledger.first().direction == "out")
    }

    @Test
    fun `wizard has three steps and switching source resets state`() {
        val state = ImportUiState(step = 3, source = "personal", rows = listOf("x"))
        val switched = switchSource(state, "ledger")
        assertEquals(1, switched.step)
        assertEquals("ledger", switched.source)
        assertTrue(switched.rows.isEmpty())
        assertEquals("groups", ImportUiState().disabledSource)
    }
}
