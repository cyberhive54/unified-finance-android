package com.ezfinance.app.data.munim

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPhase3Test {

    private fun user(text: String) = StoredChatMessage("user", text)
    private fun assistant(text: String, toolId: String? = null) = StoredChatMessage(
        "assistant", text,
        toolCalls = toolId?.let { listOf(StoredToolCall(it, "account_balances", "{}")) } ?: emptyList(),
    )
    private fun tool(text: String, id: String) = StoredChatMessage("tool", text, toolCallId = id)

    @Test
    fun `retention trim keeps newest turns and never splits tool pairs`() {
        val messages = listOf(
            user("u1"), assistant("a1", "c1"), tool("r1", "c1"),
            user("u2"), assistant("a2"),
            user("u3"), assistant("a3", "c3"), tool("r3", "c3"),
        )
        val trimmed = trimStoredMessages(messages, maxTurns = 2)
        assertEquals(listOf("u2", "a2", "u3", "a3", "r3"), trimmed.map { it.content })
    }

    @Test
    fun `sanitize drops orphan tool results and dangling tool calls`() {
        val messages = listOf(
            user("u1"), assistant("a1", "c1"), tool("r1", "c1"),
            tool("orphan", "nope"),
            user("u2"), assistant("a2", "c2"), // dangling: no result follows
        )
        val clean = sanitizeStoredMessages(messages)
        assertEquals(listOf("u1", "a1", "r1", "u2"), clean.map { it.content })
    }

    @Test
    fun `request trim respects char budget atomically and keeps system`() {
        val messages = listOf(
            MunimChatMessage("system", "sys"),
            MunimChatMessage("user", "x".repeat(100)),
            MunimChatMessage("assistant", "y".repeat(100)),
            MunimChatMessage("user", "short"),
            MunimChatMessage("assistant", "ok"),
        )
        val trimmed = trimHistoryForRequest(messages, maxChars = 50)
        assertEquals("system", trimmed.first().role)
        assertEquals(listOf("short", "ok"), trimmed.drop(1).map { it.content })
    }

    @Test
    fun `stored history serializes and round trips`() {
        val history = StoredMunimHistory(
            messages = listOf(user("hi"), assistant("hello")),
            lines = listOf(
                StoredUiLine(kind = "user", text = "hi", ts = 42L),
                StoredUiLine(kind = "note", text = "saved"),
            ),
            pending = StoredPending("c1", "add_transaction", """{"amount":5}"""),
            sessionTokens = 123,
        )
        val json = Json.encodeToString(StoredMunimHistory.serializer(), history)
        val back = Json.decodeFromString(StoredMunimHistory.serializer(), json)
        assertEquals(history, back)
    }

    @Test
    fun `line trim mirrors message trim by user turns`() {
        val lines = listOf(
            StoredUiLine(kind = "user", text = "u1"),
            StoredUiLine(kind = "assistant", text = "a1"),
            StoredUiLine(kind = "user", text = "u2"),
            StoredUiLine(kind = "note", text = "n2"),
            StoredUiLine(kind = "user", text = "u3"),
            StoredUiLine(kind = "assistant", text = "a3"),
        )
        val trimmed = trimStoredLines(lines, maxTurns = 2)
        assertEquals(listOf("u2", "n2", "u3", "a3"), trimmed.map { it.text })
    }
}
