package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ExchangeRateInsert
import com.ezfinance.app.data.model.ExchangeRateRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExchangeRatesRepositoryTest {

    private class FakeExchangeSource(
        val rows: MutableList<ExchangeRateRow> = mutableListOf(),
    ) : ExchangeDataSource {
        var upserted: List<ExchangeRateInsert> = emptyList()
        override suspend fun listRates(userId: String) = rows.toList()
        override suspend fun insertRate(row: ExchangeRateInsert): ExchangeRateRow {
            val created = ExchangeRateRow(
                userId = row.userId, fromCurrency = row.fromCurrency, toCurrency = row.toCurrency,
                rate = row.rate, asOf = row.asOf, source = row.source,
            )
            rows.add(created)
            return created
        }
        override suspend fun upsertRates(userId: String, newRows: List<ExchangeRateInsert>) {
            upserted = newRows
        }
    }

    private class FakeFrankfurter(val snapshot: FrankfurterSnapshot) : FrankfurterSource {
        var requestedTo: List<String>? = null
        override suspend fun fetchLatest(from: String, to: List<String>): Result<FrankfurterSnapshot> {
            requestedTo = to
            return Result.success(snapshot)
        }
    }

    private fun repository(
        source: FakeExchangeSource,
        frankfurter: FrankfurterSource = FakeFrankfurter(FrankfurterSnapshot("2026-12-11", emptyMap())),
    ) = ExchangeRatesRepository(source, frankfurter, userIdProvider = { "user-1" })

    @Test
    fun `frankfurter payload parses date and rates`() {
        val snapshot = parseFrankfurter(
            """{"amount":1,"base":"USD","date":"2026-12-11","rates":{"INR":92.32,"EUR":0.91}}""",
        )
        assertEquals("2026-12-11", snapshot.date)
        assertEquals(92.32, snapshot.rates["INR"]!!, 0.0001)
        assertEquals(0.91, snapshot.rates["EUR"]!!, 0.0001)
    }

    @Test
    fun `manual rate validation matches web messages`() {
        assertEquals("Enter a positive rate.", validateManualRate("USD", "INR", "2026-12-11", 0.0))
        assertEquals("Choose the date this rate applies to.", validateManualRate("USD", "INR", "bogus", 92.0))
        assertEquals("Choose two different currencies.", validateManualRate("USD", "USD", "2026-12-11", 1.0))
        assertNull(validateManualRate("USD", "INR", "2026-12-11", 92.32))
    }

    @Test
    fun `saveManual inserts a manual row`() = runBlocking {
        val source = FakeExchangeSource()
        val saved = repository(source).saveManual("usd", "inr", "2026-12-11", 92.32).getOrThrow()
        assertEquals("USD", saved.fromCurrency)
        assertEquals("INR", saved.toCurrency)
        assertEquals("manual", saved.source)
        assertEquals(92.32, saved.rate, 0.0001)
    }

    @Test
    fun `refreshDaily upserts USD pairs from frankfurter`() = runBlocking {
        val source = FakeExchangeSource()
        val frankfurter = FakeFrankfurter(FrankfurterSnapshot("2026-12-11", mapOf("INR" to 92.32, "EUR" to 0.91)))
        val count = repository(source, frankfurter).refreshDaily("INR").getOrThrow()
        assertEquals(2, count)
        assertEquals(listOf("INR"), frankfurter.requestedTo)
        assertTrue(source.upserted.all { it.fromCurrency == "USD" && it.source == "frankfurter" })
        assertEquals(setOf("INR", "EUR"), source.upserted.map { it.toCurrency }.toSet())
    }

    @Test
    fun `load returns newest first`() = runBlocking {
        val source = FakeExchangeSource(
            mutableListOf(
                ExchangeRateRow(fromCurrency = "USD", toCurrency = "INR", rate = 91.0, asOf = "2026-12-10"),
                ExchangeRateRow(fromCurrency = "USD", toCurrency = "INR", rate = 92.0, asOf = "2026-12-11"),
            ),
        )
        val loaded = repository(source).load().getOrThrow()
        assertEquals(listOf("2026-12-11", "2026-12-10"), loaded.map { it.asOf })
    }
}
