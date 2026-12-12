package com.ezfinance.app.data.munim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimRichTextTest {

    @Test
    fun `plain text becomes a paragraph`() {
        val blocks = parseRichText("You spent 640 rupees on Swiggy.")
        assertEquals(listOf(RichBlock.Paragraph("You spent 640 rupees on Swiggy.")), blocks)
    }

    @Test
    fun `markdown table parses headers and rows`() {
        val text = "Accounts:\n\n| Account | Balance |\n|---|---|\n| HDFC 4821 | 101340 |\n| ICICI 1102 | 23244 |"
        val table = parseRichText(text).filterIsInstance<RichBlock.Table>().single()
        assertEquals(listOf("Account", "Balance"), table.headers)
        assertEquals(listOf(listOf("HDFC 4821", "101340"), listOf("ICICI 1102", "23244")), table.rows)
    }

    @Test
    fun `fenced csv renders as a table`() {
        val text = "```csv\nMerchant,Amount\nSwiggy,640\nZomato,410\n```"
        val table = parseRichText(text).filterIsInstance<RichBlock.Table>().single()
        assertEquals(listOf("Merchant", "Amount"), table.headers)
        assertEquals("Zomato", table.rows[1][0])
    }

    @Test
    fun `raw csv block renders as a table`() {
        val text = "Here:\nMerchant,Amount,Date\nSwiggy,640,05 Dec\nZomato,410,07 Dec\nBlinkit,290,09 Dec"
        val table = parseRichText(text).filterIsInstance<RichBlock.Table>().single()
        assertEquals(listOf("Merchant", "Amount", "Date"), table.headers)
        assertEquals(3, table.rows.size)
    }

    @Test
    fun `whole message raw json becomes a pretty code block`() {
        val blocks = parseRichText("""{"total":101340,"accounts":[{"name":"HDFC"}]}""")
        val code = blocks.filterIsInstance<RichBlock.Code>().single()
        assertTrue(code.text.contains("\n    \"total\": 101340"))
    }

    @Test
    fun `fenced json stays raw code`() {
        val blocks = parseRichText("```json\n{\"a\":1}\n```")
        val code = blocks.filterIsInstance<RichBlock.Code>().single()
        assertEquals("{\"a\":1}", code.text)
    }

    @Test
    fun `headings and lists parse`() {
        val text = "## This month\n- Food 6,720\n- Rent 18,000\n1. Salary credited\n2. Rent paid"
        val blocks = parseRichText(text)
        assertTrue(blocks.any { it is RichBlock.Heading && it.text == "This month" })
        assertEquals(listOf("Food 6,720", "Rent 18,000"), blocks.filterIsInstance<RichBlock.Bullets>().single().items)
        assertEquals(listOf("Salary credited", "Rent paid"), blocks.filterIsInstance<RichBlock.Ordered>().single().items)
    }

    @Test
    fun `prose sentences with commas are not mistaken for csv`() {
        val text = "You spent money on food, travel, and bills this month.\nSalary arrived on time, and savings grew a lot.\nNothing else, really, to report here."
        val blocks = parseRichText(text)
        assertTrue(blocks.none { it is RichBlock.Table })
        assertTrue(blocks.any { it is RichBlock.Paragraph })
    }
}
