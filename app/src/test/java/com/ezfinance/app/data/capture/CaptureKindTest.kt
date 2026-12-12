package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CaptureKindTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 11)
    private val refs = KindRefs(
        accountTokens = listOf("hdfc", "icici", "sbi"),
        contactTokens = listOf("rahul", "meera", "anita"),
        groupNames = listOf("Goa trip", "Flatmates"),
        goalNames = listOf("Bike fund", "Emergency fund"),
    )

    private fun parse(text: String) = parseVoice(
        text,
        contacts = listOf("Rahul Kumar", "Meera Joshi", "Anita Shah"),
        groups = listOf(GroupRef("g1", "Goa trip", listOf("Rahul Kumar", "Meera Joshi"))),
        today = today,
    )

    @Test
    fun `expense is the default for merchant spends`() {
        val p = parse("swiggy 640 kharch kiye")
        assertEquals(CaptureKind.EXPENSE, detectCaptureKind("swiggy 640 kharch kiye", p, refs).kind)
    }

    @Test
    fun `credit wording detects income even without a merchant`() {
        val text = "salary 92400 mila hdfc me"
        val p = parse(text)
        val d = detectCaptureKind(text, p, refs)
        assertEquals(CaptureKind.INCOME, d.kind)
        assertEquals(listOf("hdfc"), d.accountTokensFound)
    }

    @Test
    fun `transfer word or two accounts detect a transfer`() {
        val text = "transfer 2000 hdfc to icici"
        val d = detectCaptureKind(text, parse(text), refs)
        assertEquals(CaptureKind.TRANSFER, d.kind)
        assertEquals(listOf("hdfc", "icici"), d.accountTokensFound)

        val text2 = "hdfc se icici 2000 bheja"
        assertEquals(CaptureKind.TRANSFER, detectCaptureKind(text2, parse(text2), refs).kind)
    }

    @Test
    fun `person loans detect ledger`() {
        val text = "rahul ko 5000 diye"
        val d = detectCaptureKind(text, parse(text), refs)
        assertEquals(CaptureKind.LEDGER, d.kind)
        assertEquals("rahul", d.personToken)
    }

    @Test
    fun `settle wording detects settlement with its group`() {
        val text = "rahul settled 500 for goa trip"
        val d = detectCaptureKind(text, parse(text), refs)
        assertEquals(CaptureKind.SETTLEMENT, d.kind)
        assertEquals("Goa trip", d.groupName)
        assertEquals("rahul", d.personToken)
    }

    @Test
    fun `split utterances detect group expense`() {
        val text = "split 2400 dinner with rahul and meera"
        assertEquals(CaptureKind.GROUP_EXPENSE, detectCaptureKind(text, parse(text), refs).kind)
    }

    @Test
    fun `fund top-ups detect goal contribution`() {
        val text = "bike fund me 2000 dala"
        val d = detectCaptureKind(text, parse(text), refs)
        assertEquals(CaptureKind.GOAL_CONTRIBUTE, d.kind)
        assertEquals("Bike fund", d.goalName)
    }

    @Test
    fun `bare amounts with no merchant contact or credit stay unknown`() {
        val text = "paid 500 yesterday"
        assertEquals(CaptureKind.UNKNOWN, detectCaptureKind(text, parse(text), refs).kind)
    }

    @Test
    fun `dates cover relative phrases`() {
        assertEquals("2026-12-07", parseVoice("rent 18000 7th ko diya", emptyList(), emptyList(), today).date)
        assertEquals("2026-11-23", parseVoice("23rd ko 500 kharch kiye", emptyList(), emptyList(), today).date)
        assertEquals("2026-11-11", parseVoice("last month ka recharge 499", emptyList(), emptyList(), today).date)
        assertEquals("2026-12-04", parseVoice("last week ka swiggy 640", emptyList(), emptyList(), today).date)
        assertEquals("2026-12-10", parseVoice("yesterday swiggy 640 kharch", emptyList(), emptyList(), today).date)
        assertEquals("2026-12-05", parseVoice("5 tarikh ko 500 kharch kiye", emptyList(), emptyList(), today).date)
    }

    @Test
    fun `category suggestion distinguishes spoken words from merchant history`() {
        val explicit = parse("swiggy 640 food kharch kiye")
        assertEquals("Food" to false, categorySuggestion("swiggy 640 food kharch kiye", explicit))

        val merchantOnly = parse("swiggy 640 kharch kiye")
        assertEquals("Food" to true, categorySuggestion("swiggy 640 kharch kiye", merchantOnly))

        val cafe = parse("cafe 200 kharch kiye")
        assertEquals("Food" to true, categorySuggestion("cafe 200 kharch kiye", cafe))

        val none = parse("paid 500 yesterday")
        assertEquals(null to false, categorySuggestion("paid 500 yesterday", none))
    }

    @Test
    fun `sentence rebuild templates match the input style`() {
        assertEquals(
            "swiggy 640 kharch kiye",
            buildCaptureSentence(CaptureKind.EXPENSE, "Swiggy", "640", false, emptyMap()),
        )
        assertEquals(
            "salary 92400 mila",
            buildCaptureSentence(CaptureKind.INCOME, "Salary", "92400", true, emptyMap()),
        )
        assertEquals(
            "rahul ko 5000 diye",
            buildCaptureSentence(CaptureKind.LEDGER, "Rahul Kumar", "5000", false, mapOf("person" to "Rahul Kumar")),
        )
        assertEquals(
            "transfer 2000 hdfc to icici",
            buildCaptureSentence(
                CaptureKind.TRANSFER, "Transfer", "2000", false,
                mapOf("fromAccount" to "HDFC ··4821", "toAccount" to "ICICI ··1102"),
            ),
        )
        assertNull(buildCaptureSentence(CaptureKind.UNKNOWN, "New entry", "500", false, emptyMap()))
    }
}
