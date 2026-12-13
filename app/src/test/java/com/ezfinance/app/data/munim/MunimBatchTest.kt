package com.ezfinance.app.data.munim

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimBatchTest {

    @Test
    fun `batch title names homogeneous batches and mixed ones`() {
        assertEquals(
            "Add expense ×3",
            munimBatchTitle(listOf("add_transaction", "add_transaction", "add_transaction"), "Add expense"),
        )
        assertEquals(
            "Review 3 actions",
            munimBatchTitle(listOf("add_transaction", "add_ledger_entry", "create_contact"), "Add expense"),
        )
        assertEquals("Add expense", munimBatchTitle(listOf("add_transaction"), "Add expense"))
    }

    @Test
    fun `stored history pending batch round trips and legacy pending still decodes`() {
        val history = StoredMunimHistory(
            messages = listOf(StoredChatMessage("user", "add these")),
            pendingBatch = listOf(
                StoredPending("c1", "add_transaction", """{"amount":1}"""),
                StoredPending("c2", "add_ledger_entry", """{"amount":2}"""),
            ),
        )
        val json = Json.encodeToString(StoredMunimHistory.serializer(), history)
        val back = Json.decodeFromString(StoredMunimHistory.serializer(), json)
        assertEquals(2, back.pendingBatch.size)
        assertEquals("c2", back.pendingBatch[1].id)

        // Pre-batch stored payloads (Phase 3 single pending) still decode.
        val legacy = """{"messages":[],"lines":[],"pending":{"id":"c9","name":"add_transaction","argumentsJson":"{}"},"sessionTokens":3}"""
        val decoded = Json.decodeFromString(StoredMunimHistory.serializer(), legacy)
        assertEquals("c9", decoded.pending?.id)
        assertEquals(listOf("c9"), decoded.effectivePending().map { it.id })
        assertTrue(decoded.pendingBatch.isEmpty())
    }
}
