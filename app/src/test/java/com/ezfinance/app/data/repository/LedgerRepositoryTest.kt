package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.LedgerContactRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerSoftDeleteUpdate
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.common.FilterRange
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"
private const val NOW = "2026-11-28T10:00:00Z"

private fun row(
    id: String,
    amount: Double = 100.0,
    direction: String = "in",
    date: String = TODAY,
    contactId: String? = "c1",
    description: String = "Settlement",
    notes: String? = null,
    currency: String = "USD",
    fx: Double = 1.0,
    deleted: String? = null,
    createdAt: String = "2026-11-01T00:00:00Z",
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = "ledger",
    contactId = contactId,
    currency = currency,
    fxRateToUsd = fx,
    date = date,
    description = description,
    notes = notes,
    deletedAt = deleted,
    createdAt = createdAt,
)

private class FakeLedgerSource(
    private var rows: MutableList<TransactionRow> = mutableListOf(),
) : LedgerDataSource {
    val activities = mutableListOf<ActivityInsert>()
    var softDeleted: List<String> = emptyList()
        private set

    override suspend fun listEntries(userId: String) = rows.toList()
    override suspend fun listContacts(userId: String) = listOf(LedgerContactRow("c1", "Ranjheya"), LedgerContactRow("c2", "Zain"))
    override suspend fun listBillRefs(userId: String) = emptyList<com.ezfinance.app.data.model.LedgerBillRefRow>()
    override suspend fun listRates(userId: String, currency: String, date: String) =
        if (currency == "USD") listOf(ExchangeRateRow("USD", "USD", 1.0, date)) else emptyList()

    override suspend fun insertEntry(row: LedgerEntryInsert): TransactionRow {
        val created = row(
            id = "new-entry",
            amount = row.amount,
            direction = row.direction,
            date = row.date,
            contactId = row.contactId,
            description = row.description,
            notes = row.notes,
            currency = row.currency,
            fx = row.fxRateToUsd,
        )
        rows.add(created)
        return created
    }

    override suspend fun updateEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow {
        val index = rows.indexOfFirst { it.id == id }.also { check(it >= 0) }
        rows[index] = rows[index].copy(
            contactId = row.contactId,
            direction = row.direction,
            amount = row.amount,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
        )
        return rows[index]
    }

    override suspend fun softDelete(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int {
        val before = rows.size
        rows = rows.filterNot { it.id in ids }.toMutableList()
        softDeleted = ids
        return before - rows.size
    }

    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert {
        activities.add(row)
        return row
    }
}

class LedgerRepositoryTest {

    @Test
    fun `direction labels keep the canonical sign convention`() {
        assertEquals("You Gave", labelForDirection("in"))
        assertEquals("You Got", labelForDirection("out"))
    }

    @Test
    fun `running balance includes the current row and skips deleted rows`() {
        val rows = listOf(
            row("a", 100.0, "in", "2026-11-01"),
            row("b", 40.0, "out", "2026-11-02", createdAt = "2026-11-02T00:00:00Z"),
            row("c", 25.0, "in", "2026-11-03", createdAt = "2026-11-03T00:00:00Z"),
            row("d", 999.0, "in", "2026-11-04", deleted = NOW),
        )
        val balances = runningBalances(rows)
        assertEquals(100.0, balances["a"]!!, 1e-9)
        assertEquals(60.0, balances["b"]!!, 1e-9)
        assertEquals(85.0, balances["c"]!!, 1e-9)
        assertNull(balances["d"])
    }

    @Test
    fun `kpis use the single engine and never mix currencies`() {
        val rows = listOf(
            row("a", 320.0, "in", contactId = "c1"),
            row("b", 80.0, "out", contactId = "c2"),
            row("c", 50.0, "in", contactId = "c3", currency = "EUR"),
        )
        val kpis = ledgerKpis(rows)
        assertEquals(320.0, kpis.owed["USD"]!!, 1e-9)
        assertEquals(80.0, kpis.owe["USD"]!!, 1e-9)
        assertEquals(240.0, kpis.net["USD"]!!, 1e-9)
        assertEquals(50.0, kpis.owed["EUR"]!!, 1e-9)
    }

    @Test
    fun `filters cover search in modes type contact date and sort`() {
        val rows = listOf(
            row("a", 100.0, "in", date = "2026-11-10", contactId = "c1", notes = "cash bonus"),
            row("b", 40.0, "out", date = "2026-11-20", contactId = "c2", description = "Lunch", notes = "team"),
            row("c", 25.0, "in", date = "2026-10-10", contactId = "c1", description = "Refund"),
        )
        val contacts = listOf(LedgerContactRow("c1", "Ranjheya"), LedgerContactRow("c2", "Zain"))
        fun ids(filter: LedgerFilter) = filterLedgerEntries(rows, contacts, filter).map { it.id }

        assertEquals(listOf("b"), ids(LedgerFilter(query = "team", searchIn = "notes")))
        assertEquals(listOf("b"), ids(LedgerFilter(query = "lunch", searchIn = "description")))
        assertEquals(listOf("a", "c"), ids(LedgerFilter(query = "ranjheya", searchIn = "contacts")))
        assertEquals(listOf("b"), ids(LedgerFilter(query = "40", searchIn = "amount")))
        assertEquals(listOf("a", "c"), ids(LedgerFilter(type = "in")))
        assertEquals(listOf("b"), ids(LedgerFilter(contactId = "c2")))
        assertEquals(listOf("b", "a"), ids(LedgerFilter(range = FilterRange.Range(com.ezfinance.app.ui.common.DateRange("2026-11-01", TODAY)))))
        assertEquals(listOf("b", "a", "c"), ids(LedgerFilter(sort = "recent")))
        assertEquals(listOf("a", "b", "c"), ids(LedgerFilter(sort = "highest")))
        assertTrue(ids(LedgerFilter(range = FilterRange.NoRows)).isEmpty())
    }

    @Test
    fun `bulk soft delete writes exactly one audit row with ids and reason`() = runBlocking {
        val source = FakeLedgerSource(mutableListOf(row("a"), row("b"), row("c")))
        val repo = LedgerRepository(source, { "user-1" }, { NOW })
        repo.softDelete(listOf("a", "b"), "Duplicate entries").getOrThrow()

        assertEquals(listOf("a", "b"), source.softDeleted)
        assertEquals(1, source.activities.size)
        val audit = source.activities.first()
        assertEquals("ledger_entries_deleted", audit.kind)
        assertEquals("ledger", audit.entityType)
        assertNull(audit.entityId)
        assertEquals("Duplicate entries", (audit.metadata["reason"] as? JsonPrimitive)?.content)
        assertEquals(NOW, (audit.metadata["deleted_at"] as? JsonPrimitive)?.content)
        assertTrue(audit.summary.contains("2"))
    }

    @Test
    fun `create writes ledger source and a created audit row`() = runBlocking {
        val source = FakeLedgerSource()
        val repo = LedgerRepository(source, { "user-1" }, { NOW })
        repo.create(
            LedgerInput(amount = 100.0, direction = "in", contactId = "c1", date = TODAY, description = "Gave cash"),
        ).getOrThrow()
        assertEquals(1, source.activities.size)
        assertEquals("ledger_entry_created", source.activities.first().kind)
        assertEquals("You Gave 100.0", source.activities.first().summary)
        assertTrue(source.listEntries("user-1").first().source == "ledger")
    }

    @Test
    fun `editing contact or direction writes a field-change audit row`() = runBlocking {
        val source = FakeLedgerSource(mutableListOf(row("a", 100.0, "in", contactId = "c1")))
        val repo = LedgerRepository(source, { "user-1" }, { NOW })
        repo.update(
            "a",
            LedgerInput(amount = 100.0, direction = "out", contactId = "c2", date = TODAY, description = "Changed"),
        ).getOrThrow()
        assertEquals("ledger_entry_updated", source.activities.first().kind)
        assertTrue(source.activities.first().summary.contains("Updated"))
    }
}
