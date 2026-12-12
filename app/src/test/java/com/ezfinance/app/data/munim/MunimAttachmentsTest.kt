package com.ezfinance.app.data.munim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimAttachmentsTest {

    @Test
    fun `csv becomes a markdown table`() {
        val md = csvTextToMarkdown("merchant,amount\nSwiggy,640\nZomato,410")
        assertTrue(md.startsWith("| merchant | amount |"))
        assertTrue(md.contains("| --- | --- |"))
        assertTrue(md.contains("| Swiggy | 640 |"))
    }

    @Test
    fun `quoted commas survive parsing`() {
        val rows = parseDelimited("item,note\n\"Tea, green\",10")
        assertEquals(listOf("Tea, green", "10"), rows[1])
    }

    @Test
    fun `markdown table caps rows at 200`() {
        val text = buildString {
            append("a,b\n")
            repeat(250) { append("x$it,y$it\n") }
        }
        val md = csvTextToMarkdown(text)
        // header + separator + 200 data rows
        assertEquals(202, md.lines().size)
    }

    @Test
    fun `token estimates follow the heuristics`() {
        assertEquals(2000, estimateImageTokens(1500, 1000))
        assertEquals(1, estimateImageTokens(10, 10))
        assertEquals(3, estimateTextTokens("123456789012"))
        assertEquals(1, estimateTextTokens(""))
    }

    @Test
    fun `xlsx entries parse shared strings and plain numbers`() {
        val shared = """<?xml version="1.0"?><sst><si><t>Merchant</t></si><si><t>Amount</t></si><si><t>Swiggy</t></si></sst>"""
        val sheet = """
            <worksheet><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
            <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2"><v>640</v></c></row>
            </sheetData></worksheet>
        """.trimIndent()
        val rows = parseXlsxEntries(shared, sheet)
        assertEquals(listOf(listOf("Merchant", "Amount"), listOf("Swiggy", "640")), rows)
        val md = rowsToMarkdownTable(rows)
        assertTrue(md.contains("| Swiggy | 640 |"))
    }

    @Test
    fun `docx text extracts paragraphs`() {
        val xml = """
            <w:document><w:body>
            <w:p><w:r><w:t>Hello</w:t></w:r><w:r><w:t> world</w:t></w:r></w:p>
            <w:p><w:r><w:t>Second &amp; line</w:t></w:r></w:p>
            </w:body></w:document>
        """.trimIndent()
        assertEquals("Hello world\nSecond & line", extractDocxText(xml))
    }

    @Test
    fun `compose includes every image url in order`() {
        val payloads = listOf(
            MunimAttachmentPayload("p1.png", true, "data:image/jpeg;base64,AAA", null, listOf("data:image/jpeg;base64,BBB")),
            MunimAttachmentPayload("sheet.csv", false, null, "| a |\n| b |"),
        )
        val (text, urls) = composeUserMessage("look", payloads)
        assertEquals(listOf("data:image/jpeg;base64,AAA", "data:image/jpeg;base64,BBB"), urls)
        assertFalse(text.contains("data:image"))
    }
}
