package com.ezfinance.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun JsonObject.str(key: String): String = (getValue(key) as JsonPrimitive).content

private fun JsonObject.optStr(key: String): String? = when (val value = this[key]) {
    null, is JsonNull -> null
    is JsonPrimitive -> value.content
    else -> null
}

private fun JsonObject.dbl(key: String): Double = (getValue(key) as JsonPrimitive).double

private fun JsonObject.optDbl(key: String): Double? = when (val value = this[key]) {
    null, is JsonNull -> null
    is JsonPrimitive -> value.double
    else -> null
}

private fun JsonObject.arr(key: String): JsonArray = getValue(key) as JsonArray

private fun ledger(o: JsonObject) = LedgerEntry(
    id = o.str("id"),
    userId = o.optStr("user_id") ?: "",
    amount = o.dbl("amount"),
    direction = o.str("direction"),
    source = o.optStr("source") ?: "personal",
    accountId = o.optStr("account_id"),
    contactId = o.optStr("contact_id"),
    currency = o.optStr("currency") ?: "USD",
    fxRateToUsd = o.optDbl("fx_rate_to_usd"),
    date = o.optStr("date") ?: "",
    deletedAt = o.optStr("deleted_at"),
)

private fun expense(o: JsonObject) = SplitExpense(
    id = o.str("id"),
    payerUserId = o.optStr("payer_user_id"),
    amount = o.dbl("amount"),
    currency = o.str("currency"),
    splitRule = o.optStr("split_rule"),
    deletedAt = o.optStr("deleted_at"),
)

private fun share(o: JsonObject) = SplitShare(
    id = o.str("id"),
    splitExpenseId = o.str("split_expense_id"),
    userId = o.optStr("user_id"),
    contactId = o.optStr("contact_id"),
    shareAmount = o.dbl("share_amount"),
    paidAmount = o.optDbl("paid_amount"),
    currency = o.str("currency"),
)

private fun settlement(o: JsonObject) = Settlement(
    id = o.str("id"),
    fromUserId = o.str("from_user_id"),
    toUserId = o.str("to_user_id"),
    amount = o.dbl("amount"),
    currency = o.str("currency"),
)

private fun rate(o: JsonObject) = RateSnapshot(
    rateToUsd = o.dbl("rateToUsd"),
    asOf = o.str("asOf"),
    estimated = (o["estimated"] as JsonPrimitive).boolean,
)

private fun balance(o: JsonObject): BalanceInput = if (o["userId"] != null) {
    BalanceInput.Net(o.str("userId"), o.dbl("amount"), o.str("currency"))
} else {
    BalanceInput.Pairwise(o.str("fromUserId"), o.str("toUserId"), o.dbl("amount"), o.str("currency"))
}

/** Runs the Kotlin port against every vector computed by the web engine. */
class BalanceGoldenTest {

    private val fixtureText = requireNotNull(
        requireNotNull(javaClass.classLoader).getResourceAsStream("balance-golden.json"),
    ).bufferedReader().use { it.readText() }
    private val cases = Json.parseToJsonElement(fixtureText).jsonObject["cases"]!!.jsonArray

    @Test
    fun `all web engine golden vectors pass`() {
        assertEquals(33, cases.size)
        cases.forEach { verify(it.jsonObject) }
    }

    private fun runCase(fn: String, input: JsonObject): Any = when (fn) {
            "computeAccountBalance" -> BalanceEngine.computeAccountBalance(
                input.arr("entries").map { ledger(it.jsonObject) },
                input.str("accountId"),
                input.optDbl("openingBalance") ?: 0.0,
            )
            "computeContactBalance" -> BalanceEngine.computeContactBalance(
                input.arr("entries").map { ledger(it.jsonObject) },
                input.str("contactId"),
            )
            "computeSplitNet" -> BalanceEngine.computeSplitNet(
                input.arr("expenses").map { expense(it.jsonObject) },
                input.arr("shares").map { share(it.jsonObject) },
                input.arr("settlements").map { settlement(it.jsonObject) },
                input.str("memberId"),
                input.optStr("currency"),
            )
            "simplifyDebts" -> BalanceEngine.simplifyDebts(input.arr("balances").map { balance(it.jsonObject) })
            "convertToDisplay" -> BalanceEngine.convertToDisplay(
                input["amountByCurrency"]!!.jsonObject.entries.associate { it.key to (it.value as JsonPrimitive).double },
                input["rates"]!!.jsonObject.entries.associate { it.key to rate(it.value.jsonObject) },
                input.str("displayCurrency"),
            )
            "groupBalancesByCurrency" -> BalanceEngine.groupBalancesByCurrency(
                input.arr("entries").map { ledger(it.jsonObject) },
            )
            else -> error("unknown function $fn")
        }

    private fun verify(vector: JsonObject) {
        val id = vector.str("id")
        val fn = vector.str("function")
        val input = vector["input"]!!.jsonObject

        if ((vector["throws"] as? JsonPrimitive)?.boolean == true) {
            val error = assertThrows(id, IllegalArgumentException::class.java) { runCase(fn, input) }
            assertTrue(id, error.message?.contains(vector.str("messageContains")) == true)
            return
        }

        when (fn) {
            "computeAccountBalance", "computeContactBalance", "computeSplitNet" ->
                assertEquals(id, vector.dbl("expected"), runCase(fn, input) as Double, 1e-9)

            "simplifyDebts" -> {
                @Suppress("UNCHECKED_CAST")
                val actual = runCase(fn, input) as List<SimplifiedDebt>
                val expected = vector["expected"]!!.jsonArray
                assertEquals(id, expected.size, actual.size)
                expected.forEachIndexed { index, element ->
                    val o = element.jsonObject
                    assertEquals("$id[$index].from", o.str("fromUserId"), actual[index].fromUserId)
                    assertEquals("$id[$index].to", o.str("toUserId"), actual[index].toUserId)
                    assertEquals("$id[$index].currency", o.str("currency"), actual[index].currency)
                    assertEquals("$id[$index].amount", o.dbl("amount"), actual[index].amount, 1e-9)
                }
            }

            "convertToDisplay" -> {
                val actual = runCase(fn, input) as DisplayConversion
                val expected = vector["expected"]!!.jsonObject
                assertEquals(id, expected.dbl("value"), actual.value, 1e-9)
                assertEquals(id, (expected["estimated"] as JsonPrimitive).boolean, actual.estimated)
            }

            "groupBalancesByCurrency" -> {
                @Suppress("UNCHECKED_CAST")
                val actual = runCase(fn, input) as Map<String, Double>
                val expected = vector["expected"]!!.jsonObject
                assertEquals(id, expected.size, actual.size)
                expected.entries.forEach { (currency, value) ->
                    assertEquals("$id.$currency", (value as JsonPrimitive).double, actual.getValue(currency), 1e-9)
                }
            }
        }
    }
}
