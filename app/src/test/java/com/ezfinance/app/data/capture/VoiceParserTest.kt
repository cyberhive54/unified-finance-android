package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class VoiceParserTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 11)
    private val contacts = listOf("Rahul Sharma", "Aman Gupta", "Meera Nair")
    private val groups = listOf(
        GroupRef("g1", "Goa trip", listOf("Rahul Sharma", "Aman Gupta", "Meera Nair")),
        GroupRef("g2", "Office lunch", listOf("Rahul Sharma", "Kiran Patel")),
    )

    private fun parse(text: String) = parseVoice(text, contacts, groups, today)

    @Test
    fun `plan fixture - kal paanch sau sabzi kharch yesterday groceries`() {
        val p = parse("kal paanch sau rupay sabzi par kharch kiye")
        assertEquals(500.0, p.amount!!, 0.0)
        assertEquals("out", p.direction)
        assertEquals("sabzi", p.merchant)
        assertEquals("Groceries", p.categoryHint)
        assertEquals("2026-12-10", p.date)
    }

    @Test
    fun `plan fixture - Rahul ko dhai hazaar diye is ledger you gave`() {
        val p = parse("Rahul ko dhai hazaar diye")
        assertEquals(2500.0, p.amount!!, 0.0)
        assertEquals("Rahul Sharma", p.contactName)
        assertEquals("out", p.direction)
        assertFalse(p.isSplit)
    }

    @Test
    fun `plan fixture - salary mili ek lakh do hazaar is income`() {
        val p = parse("salary mili ek lakh do hazaar")
        assertEquals(102000.0, p.amount!!, 0.0)
        assertEquals("in", p.direction)
    }

    @Test
    fun `plan fixture - pizza split with uniquely matching group`() {
        val p = parse("pizza ke 600, main Rahul aur Aman ke saath split karo")
        assertEquals(600.0, p.amount!!, 0.0)
        assertTrue(p.isSplit)
        assertEquals("g1", p.groupId)
        assertEquals(listOf("Rahul Sharma", "Aman Gupta"), p.splitPeople)
        assertFalse(p.needsGroupPick)
    }

    @Test
    fun `plan fixture - petrol dalwaya is fuel transaction`() {
        val p = parse("petrol 1000 ka dalwaya")
        assertEquals(1000.0, p.amount!!, 0.0)
        assertEquals("petrol", p.merchant)
        assertEquals("Fuel", p.categoryHint)
        assertEquals("out", p.direction)
    }

    @Test
    fun `word amounts - sau alone, dedh, aadha, digits with lakh`() {
        assertEquals(100.0, parse("sau rupay kharch").amount!!, 0.0)
        assertEquals(150.0, parse("dedh sau kharch kiye").amount!!, 0.0)
        assertEquals(50.0, parse("aadha sau diya").amount!!, 0.0)
        assertEquals(200000.0, parse("2 lakh salary mili").amount!!, 0.0)
        assertEquals(1500.0, parse("1500 rupay kharch").amount!!, 0.0)
    }

    @Test
    fun `decimal point amounts follow standard reading`() {
        // Mathematically: 5.5 x 100 = 550; 1.5 x 100 = 150.
        // (Plan example "ek point paanch sau (=550)" appears to be a typo for paanch point paanch.)
        assertEquals(550.0, parse("paanch point paanch sau kharch").amount!!, 0.0)
        assertEquals(150.0, parse("ek point paanch sau kharch").amount!!, 0.0)
    }

    @Test
    fun `english number words parse`() {
        assertEquals(250.0, parse("paid two hundred fifty rupees").amount ?: 0.0, 0.0)
    }

    @Test
    fun `kal defaults yesterday but future words mean tomorrow`() {
        assertEquals("2026-12-10", parse("kal 500 diye").date)
        assertEquals("2026-12-12", parse("kal 500 dunga").date)
        assertEquals("2026-12-12", parse("tomorrow 500 kharch karunga").date)
        assertEquals("2026-12-11", parse("aaj 500 kharch kiye").date)
    }

    @Test
    fun `tarikh date clamps to current month`() {
        assertEquals("2026-12-05", parse("5 tarikh ko 500 kharch kiye").date)
        assertEquals("2026-12-31", parse("40 tarikh ko 500 kharch").date)
    }

    @Test
    fun `no amount flags amount-missing gracefully`() {
        val p = parse("sabzi par kharch kiye")
        assertNull(p.amount)
        assertTrue(p.amountMissing)
        assertEquals("sabzi", p.merchant)
    }

    @Test
    fun `credit words route income`() {
        val p = parse("refund aaya 2000 rupay")
        assertEquals("in", p.direction)
        assertEquals(2000.0, p.amount!!, 0.0)
    }

    @Test
    fun `split without unique group needs a group pick with note`() {
        // Rahul + Kiran: no group in fixtures contains both (g2 has Rahul+Kiran -> actually unique),
        // use Meera + Kiran via invented contact list instead.
        val p = parseVoice(
            "lunch ke 800, Meera aur Kiran ke saath split karo",
            contacts + "Kiran Patel",
            groups,
            today,
        )
        assertTrue(p.isSplit)
        assertEquals(null, p.groupId)
        assertTrue(p.needsGroupPick)
        assertTrue(p.note!!.contains("Meera"))
    }

    @Test
    fun `fuzzy contact spelling within edit distance two matches`() {
        val p = parse("Rahull ko 300 diye")
        assertEquals("Rahul Sharma", p.contactName)
    }

    @Test
    fun `digits in dates are not mistaken for amounts`() {
        val p = parse("5 tarikh ko 750 kharch kiye")
        assertEquals(750.0, p.amount!!, 0.0)
        assertEquals("2026-12-05", p.date)
    }
}
