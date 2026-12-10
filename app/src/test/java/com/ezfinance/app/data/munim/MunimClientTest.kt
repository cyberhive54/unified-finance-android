package com.ezfinance.app.data.munim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimClientTest {

    private val client = MunimClient()

    @Test
    fun `https endpoints are accepted`() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            client.endpoint("https://api.openai.com/v1", "chat/completions"),
        )
    }

    @Test
    fun `cleartext non-local endpoints are refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            client.endpoint("http://provider.example.com/v1", "chat/completions")
        }
    }

    @Test
    fun `localhost gateway is exempt for local providers`() {
        assertTrue(
            client.endpoint("http://localhost:1234/v1", "models")
                .startsWith("http://localhost:1234/v1/models"),
        )
    }

    @Test
    fun `tool gating classification matches the threat model`() {
        val registry = MunimToolRegistry()
        assertEquals(ToolKind.READ, registry.kindOf("search_transactions"))
        assertEquals(ToolKind.CREATE, registry.kindOf("add_transaction"))
        assertEquals(ToolKind.GATED, registry.kindOf("delete_transaction"))
        assertEquals(ToolKind.GATED, registry.kindOf("settle_up"))
        assertEquals(ToolKind.GATED, registry.kindOf("totally_made_up_tool"))
    }
}
