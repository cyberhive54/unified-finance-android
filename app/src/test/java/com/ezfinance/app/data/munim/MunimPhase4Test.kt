package com.ezfinance.app.data.munim

import com.ezfinance.app.ui.feature.munim.munimToolArgsSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPhase4Test {

    @Test
    fun `tool args summary compacts json object entries`() {
        assertEquals(
            "description: Swiggy · amount: 640.0 · direction: out",
            munimToolArgsSummary("""{"description":"Swiggy","amount":640.0,"direction":"out"}"""),
        )
        assertEquals("", munimToolArgsSummary("{}"))
        assertEquals("", munimToolArgsSummary("not json at all {"))
    }

    @Test
    fun `tool args summary truncates long values and caps entries`() {
        val long = "x".repeat(200)
        val summary = munimToolArgsSummary(
            """{"a":"$long","b":"1","c":"2","d":"3","e":"4"}""",
        )
        val parts = summary.split(" · ")
        assertEquals(3, parts.size)
        assertTrue(parts[0].length <= 48)
    }

    @Test
    fun `confirm fields default empty and deletes are destructive in registry kinds`() {
        val action = PendingMunimAction(
            toolName = "delete_transaction",
            title = "Delete",
            diffLines = listOf("Before: x"),
            beforeText = "x",
            execute = { ToolAuto("{}") },
        )
        assertTrue(action.fields.isEmpty())
        assertEquals(false, action.destructive)
        val registry = MunimToolRegistry()
        assertEquals(ToolKind.GATED, registry.kindOf("delete_transaction"))
        assertEquals(ToolKind.GATED, registry.kindOf("settle_up"))
    }
}
