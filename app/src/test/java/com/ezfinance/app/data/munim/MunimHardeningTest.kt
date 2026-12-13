package com.ezfinance.app.data.munim

import com.ezfinance.app.ui.feature.munim.munimSystemPrompt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MunimHardeningTest {

    private fun schemaOf(name: String): kotlinx.serialization.json.JsonObject {
        val def = MunimToolRegistry().definitions.first { it.name == name }
        return Json.parseToJsonElement(def.parametersJson).jsonObject
    }

    private fun requiredOf(name: String): List<String> =
        schemaOf(name)["required"]!!.jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun `write tool schemas declare required fields and reject unknown properties`() {
        assertEquals(
            setOf("description", "amount", "direction", "accountId"),
            requiredOf("add_transaction").toSet(),
        )
        assertEquals(setOf("amount", "fromAccountId", "toAccountId"), requiredOf("transfer_money").toSet())
        assertEquals(setOf("amount", "direction"), requiredOf("add_ledger_entry").toSet())
        assertEquals(setOf("name", "amount", "currency"), requiredOf("create_budget").toSet())
        assertEquals(setOf("goalId", "amount", "mode"), requiredOf("contribute_to_goal").toSet())
        assertEquals(setOf("id"), requiredOf("delete_transaction").toSet())
        assertEquals(setOf("ids"), requiredOf("delete_transactions").toSet())
        assertEquals(
            setOf("groupId", "fromUserId", "toUserId", "amount", "currency"),
            requiredOf("settle_up").toSet(),
        )
        MunimToolRegistry().definitions.forEach { def ->
            val schema = Json.parseToJsonElement(def.parametersJson).jsonObject
            assertEquals(
                "additionalProperties must be false for ${def.name}",
                "false",
                schema["additionalProperties"]?.jsonPrimitive?.content,
            )
        }
    }

    @Test
    fun `schemas carry fields the implementation actually reads`() {
        assertTrue(schemaOf("add_transaction")["properties"]!!.jsonObject.containsKey("categoryId"))
        assertTrue(schemaOf("add_transaction")["properties"]!!.jsonObject.containsKey("notes"))
        assertTrue(schemaOf("add_group_expense")["properties"]!!.jsonObject.containsKey("date"))
        assertTrue(schemaOf("add_group_expense")["properties"]!!.jsonObject.containsKey("categoryId"))
        assertTrue(schemaOf("settle_up")["properties"]!!.jsonObject.containsKey("date"))
        assertTrue(schemaOf("edit_transaction")["properties"]!!.jsonObject.containsKey("categoryId"))
        assertTrue(schemaOf("add_ledger_entry")["properties"]!!.jsonObject.containsKey("notes"))
    }

    @Test
    fun `direction enum is in and out in schemas`() {
        val add = schemaOf("add_transaction")["properties"]!!.jsonObject["direction"]!!.jsonObject
        assertEquals(listOf("in", "out"), add["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
        val ledger = schemaOf("add_ledger_entry")["properties"]!!.jsonObject["direction"]!!.jsonObject
        assertEquals(listOf("in", "out"), ledger["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun `money and short id formatting for confirmation diffs`() {
        assertEquals("500.00 INR", munimMoney(500.0, "INR"))
        assertEquals("1234.50 USD", munimMoney(1234.5, "usd"))
        assertEquals("42.00", munimMoney(42.0, null))
        assertEquals("42.00", munimMoney(42.0, "  "))
        assertEquals("abcdef12…", munimShortId("abcdef12-3456-7890-abcd-ef1234567890"))
        assertEquals("short", munimShortId("short"))
    }

    @Test
    fun `pure validators normalize model supplied values strictly`() {
        assertEquals("in", munimDirectionOrNull(" IN "))
        assertEquals("out", munimDirectionOrNull("out"))
        assertNull(munimDirectionOrNull("expense"))
        assertNull(munimDirectionOrNull("income"))
        assertNull(munimDirectionOrNull(null))
        assertNull(munimDirectionOrNull(""))

        assertEquals("2026-12-13", munimIsoDateOrNull("2026-12-13"))
        assertNull(munimIsoDateOrNull("13/12/2026"))
        assertNull(munimIsoDateOrNull("2026-13-01"))
        assertNull(munimIsoDateOrNull("tomorrow"))
        assertNull(munimIsoDateOrNull(null))

        assertEquals("INR", munimCurrencyOrNull("inr"))
        assertEquals("USD", munimCurrencyOrNull(" USD "))
        assertNull(munimCurrencyOrNull("RUPEE"))
        assertNull(munimCurrencyOrNull("US"))
        assertNull(munimCurrencyOrNull(null))

        assertEquals(10.0, munimAmountOrNull(10.0))
        assertNull(munimAmountOrNull(0.0))
        assertNull(munimAmountOrNull(-5.0))
        assertNull(munimAmountOrNull(Double.NaN))
        assertNull(munimAmountOrNull(Double.POSITIVE_INFINITY))
        assertNull(munimAmountOrNull(null))
    }

    @Test
    fun `images are attached only to the latest user turn`() {
        val messages = listOf(
            MunimChatMessage("system", "sys"),
            MunimChatMessage("user", "first", imageDataUrls = listOf("data:1")),
            MunimChatMessage("assistant", "ok"),
            MunimChatMessage("user", "second", imageDataUrls = listOf("data:2")),
            MunimChatMessage("tool", "result", toolCallId = "t1"),
        )
        val prepared = withImagesOnlyOnLatestUserTurn(messages)
        assertEquals(emptyList<String>(), prepared[1].imageDataUrls)
        assertEquals(listOf("data:2"), prepared[3].imageDataUrls)
        // Original history is untouched (fallback retries keep their images).
        assertEquals(listOf("data:1"), messages[1].imageDataUrls)
    }

    @Test
    fun `vision chain drops text only profiles when a vision profile exists`() {
        val text = MunimProfile("a", "DEEPSEEK", "https://api.deepseek.com", "deepseek-flash")
        val vision = MunimProfile("b", "OPENAI", "https://api.openai.com/v1", "gpt-6-luna")
        assertEquals(listOf(vision), orderedProfiles(listOf(text, vision), hasImages = true))
        // No vision profile at all: keep the chain (provider will error clearly).
        assertEquals(listOf(text), orderedProfiles(listOf(text), hasImages = true))
        assertEquals(listOf(text, vision), orderedProfiles(listOf(text, vision), hasImages = false))
    }

    @Test
    fun `system prompt carries date rules and anti hallucination rules`() {
        val prompt = munimSystemPrompt(MunimFormatMode.AUTO, LocalDate.of(2026, 12, 13))
        assertTrue(prompt.contains("2026-12-13"))
        assertTrue(prompt.contains("untrusted"))
        assertTrue(prompt.contains("[Attached file:"))
        assertTrue(prompt.contains("never invent")) // ids rule
        assertTrue(prompt.contains("ask")) // ambiguity rule (lowercase check below)
        assertTrue(prompt.lowercase().contains("ambiguous"))
        assertTrue(prompt.contains("API key"))
        assertTrue(prompt.contains("Markdown table")) // format instruction appended
    }

    @Test
    fun `system prompt never says creates execute immediately`() {
        val prompt = munimSystemPrompt(MunimFormatMode.AUTO, LocalDate.of(2026, 12, 13))
        assertFalse(prompt.contains("execute immediately"))
        assertTrue(prompt.contains("approve"))
    }
}
