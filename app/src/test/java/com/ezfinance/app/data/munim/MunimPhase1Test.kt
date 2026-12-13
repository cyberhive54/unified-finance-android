package com.ezfinance.app.data.munim

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.repository.TransactionItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPhase1Test {

    private val registry = MunimToolRegistry()

    @Test
    fun `twelve new read tools are registered as auto reads`() {
        val expected = listOf(
            "list_ledger_entries", "list_categories", "group_detail",
            "analytics_summary", "reports_summary", "get_transaction_detail",
            "get_contact_detail", "budget_goal_detail", "recurring_status",
            "exchange_rates_list", "recent_activity_feed", "account_activity",
        )
        val names = registry.definitions.map { it.name }
        expected.forEach { name ->
            assertTrue("missing tool $name", name in names)
            assertEquals("$name must auto-run", ToolKind.READ, registry.kindOf(name))
        }
        assertEquals(43, names.size)
    }

    @Test
    fun `six new write tools are registered confirm gated`() {
        val expected = mapOf(
            "create_account" to ToolKind.CREATE,
            "edit_account" to ToolKind.GATED,
            "edit_ledger_entry" to ToolKind.GATED,
            "edit_budget" to ToolKind.GATED,
            "edit_goal" to ToolKind.GATED,
            "edit_contact" to ToolKind.GATED,
        )
        expected.forEach { (name, kind) ->
            assertTrue("missing tool $name", registry.definitions.any { it.name == name })
            assertEquals("$name kind", kind, registry.kindOf(name))
        }
        // add_bill is functional now (photo in chat), not the old stub.
        val bill = registry.definitions.first { it.name == "add_bill" }
        assertTrue(bill.description.contains("photo attached"))
        assertEquals(ToolKind.CREATE, registry.kindOf("add_bill"))
    }

    @Test
    fun `detail and report read schemas pin their required inputs`() {
        fun required(name: String): Set<String> {
            val def = registry.definitions.first { it.name == name }
            val schema = Json.parseToJsonElement(def.parametersJson).jsonObject
            return schema["required"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet()
        }
        assertEquals(setOf("groupId"), required("group_detail"))
        assertEquals(setOf("id"), required("get_transaction_detail"))
        assertEquals(setOf("contactId"), required("get_contact_detail"))
        assertEquals(setOf("kind", "id"), required("budget_goal_detail"))

        val reports = Json.parseToJsonElement(
            registry.definitions.first { it.name == "reports_summary" }.parametersJson,
        ).jsonObject["properties"]!!.jsonObject["preset"]!!.jsonObject
        assertEquals(
            listOf("ALL", "THIS_MONTH", "LAST_30_DAYS", "LAST_90_DAYS", "CUSTOM"),
            reports["enum"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        val detailKind = Json.parseToJsonElement(
            registry.definitions.first { it.name == "budget_goal_detail" }.parametersJson,
        ).jsonObject["properties"]!!.jsonObject["kind"]!!.jsonObject
        assertEquals(
            listOf("budget", "goal"),
            detailKind["enum"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun `account activity aggregates in out count and last date per account`() {
        fun item(id: String, accountId: String?, direction: String, amount: Double, date: String) =
            TransactionItem(
                id = id, description = "x", amount = amount, direction = direction,
                currency = "INR", date = date, accountId = accountId, categoryId = null,
                hasAttachment = false, fxRateToUsd = 0.012,
            )
        fun account(id: String, name: String) = AccountRow(
            id = id, userId = "u1", name = name, type = "savings", currency = "INR",
            openingBalance = 0.0, institution = null, isActive = true,
        )
        val items = listOf(
            item("1", "a1", "in", 1000.0, "2026-12-01"),
            item("2", "a1", "out", 250.0, "2026-12-05"),
            item("3", "a1", "out", 50.0, "2026-11-01"), // outside window
            item("4", "a2", "in", 500.0, "2026-12-10"),
            item("5", null, "in", 999.0, "2026-12-10"), // no account: skipped
        )
        val rows = munimAccountActivity(items, listOf(account("a1", "HDFC"), account("a2", "Cash")), null, "2026-11-15", "2026-12-31")
        assertEquals(2, rows.size)
        val hdfc = rows.first { it.accountId == "a1" }
        assertEquals("HDFC", hdfc.accountName)
        assertEquals(1000.0, hdfc.income, 0.001)
        assertEquals(250.0, hdfc.expenses, 0.001)
        assertEquals(750.0, hdfc.net, 0.001)
        assertEquals(2, hdfc.count)
        assertEquals("2026-12-05", hdfc.lastDate)

        val onlyCash = munimAccountActivity(items, listOf(account("a1", "HDFC"), account("a2", "Cash")), "a2", "2026-11-15", "2026-12-31")
        assertEquals(listOf("a2"), onlyCash.map { it.accountId })
    }
}
