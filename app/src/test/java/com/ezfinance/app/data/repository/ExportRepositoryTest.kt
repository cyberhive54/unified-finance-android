package com.ezfinance.app.data.repository

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class ExportRepositoryTest {

    @Test
    fun `csv cells are always quoted with rfc doubling and formula prefixes neutralised`() {
        assertEquals("\"plain\"", escapeCsvCell("plain"))
        assertEquals("\"Coffee, \"\"large\"\"\"", escapeCsvCell("Coffee, \"large\""))
        assertEquals("\"'=SUM(A1:A2)\"", escapeCsvCell("=SUM(A1:A2)"))
        assertEquals("\"'+alice@example.com\"", escapeCsvCell("+alice@example.com"))
        assertEquals("\"'@handle\"", escapeCsvCell("@handle"))
        assertEquals("\"'-12\"", escapeCsvCell("-12"))
        assertEquals("\"42\"", escapeCsvCell(42))
        assertEquals("\"\"", escapeCsvCell(null))
    }

    @Test
    fun `export produces exactly four named files with escaped rows`() {
        val files = buildExportFiles(
            ExportInput(
                personal = listOf(listOf("2026-11-01", "Coffee, \"large\"", "Uncategorized", "Expense", 45.0, "USD")),
                ledger = listOf(listOf("2026-11-02", "Ranjheya", "You Gave", 100.0, "USD", "=formula")),
                groups = listOf(listOf("Weekend", "2026-11-03", "Dinner", "equal", 80.0, "USD", 2)),
                generatedAt = "2026-11-28T10:00:00Z",
            ),
        )
        assertEquals(
            listOf("groups.csv", "ledger.csv", "personal.csv", "snapshot.json"),
            files.keys.sorted(),
        )
        assertTrue(files.getValue("personal.csv").contains("\"Coffee, \"\"large\"\"\""))
        assertTrue(files.getValue("ledger.csv").contains("\"'=formula\""))
        assertTrue(files.getValue("groups.csv").startsWith("\"Group\",\"Date\",\"Title\",\"Split rule\",\"Amount\",\"Currency\",\"Shares\""))
    }

    @Test
    fun `zip archive round trips every entry`() {
        val original = mapOf("personal.csv" to "a,b\n1,2", "snapshot.json" to "{}")
        val archive = writeExportZip(original)
        val extracted = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                extracted[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        assertEquals(original, extracted)
    }

    @Test
    fun `snapshot counts and generated_at are present`() {
        val files = buildExportFiles(ExportInput(generatedAt = "2026-11-28T10:00:00Z"))
        val snapshot = kotlinx.serialization.json.Json.parseToJsonElement(files.getValue("snapshot.json")).jsonObject
        assertEquals("2026-11-28T10:00:00Z", snapshot["generated_at"]?.jsonPrimitive?.content)
        val counts = snapshot["counts"]?.jsonObject ?: JsonObject(emptyMap())
        assertEquals("0", counts["personal"]?.jsonPrimitive?.content)
        assertEquals("0", counts["ledger"]?.jsonPrimitive?.content)
        assertEquals("0", counts["split"]?.jsonPrimitive?.content)
        assertTrue(snapshot["personal"]?.jsonArray != null)
    }
}
