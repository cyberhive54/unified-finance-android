package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AccountUpdate
import com.ezfinance.app.data.model.LedgerEntryRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSource(
    private val rows: List<AccountRow> = emptyList(),
    private val entries: List<LedgerEntryRow> = emptyList(),
    private val failure: Throwable? = null,
) : AccountsDataSource {
    var lastUserId: String? = null
        private set
    var inserted: AccountInsert? = null
        private set
    var updated: AccountUpdate? = null
        private set

    override suspend fun listAccounts(userId: String): List<AccountRow> {
        lastUserId = userId
        failure?.let { throw it }
        return rows
    }

    override suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow> = entries

    override suspend fun createAccount(row: AccountInsert): AccountRow {
        failure?.let { throw it }
        inserted = row
        return AccountRow(
            id = "new-account",
            userId = row.userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
        )
    }

    override suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow {
        failure?.let { throw it }
        updated = row
        return AccountRow(
            id = id,
            userId = userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            notes = row.notes,
        )
    }
}

private fun row(id: String = "a1", opening: Double = 250.0) = AccountRow(
    id = id,
    userId = "user-1",
    name = "Checking",
    type = "checking",
    currency = "USD",
    openingBalance = opening,
)

private fun entry(id: String, accountId: String, amount: Double, direction: String, deleted: String? = null) =
    LedgerEntryRow(
        id = id,
        userId = "user-1",
        amount = amount,
        direction = direction,
        source = "personal",
        accountId = accountId,
        currency = "USD",
        date = "2026-01-01",
        deletedAt = deleted,
    )

class AccountsRepositoryTest {

    @Test
    fun `load uses the signed in user and derives balances from the ported engine`() = runBlocking {
        val source = FakeSource(
            rows = listOf(row()),
            entries = listOf(
                entry("in", "a1", 100.0, "in"),
                entry("out", "a1", 30.0, "out"),
                entry("deleted", "a1", 500.0, "in", "2026-02-01T00:00:00Z"),
                entry("other", "a2", 700.0, "in"),
            ),
        )
        val result = AccountsRepository(source) { "user-1" }.load()

        assertTrue(result.isSuccess)
        val snapshot = result.getOrThrow()
        assertEquals("user-1", source.lastUserId)
        assertEquals(320.0, snapshot.accounts.first().balance, 1e-9)
        assertEquals(320.0, snapshot.totalByCurrency.getValue("USD"), 1e-9)
    }

    @Test
    fun `load surfaces repository errors`() = runBlocking {
        val result = AccountsRepository(FakeSource(failure = RuntimeException("network down"))) { "user-1" }.load()
        assertTrue(result.isFailure)
        assertEquals("network down", result.exceptionOrNull()?.message)
    }

    @Test
    fun `create normalises input and never writes an invalid row`() = runBlocking {
        val source = FakeSource()
        val repo = AccountsRepository(source) { "user-1" }

        assertTrue(repo.create(AccountInput("", "checking", "USD", 0.0)).isFailure)
        assertNull(source.inserted)

        val result = repo.create(AccountInput("  Savings ", "savings", "usd", 100.0))
        assertTrue(result.isSuccess)
        assertEquals("Savings", source.inserted?.name)
        assertEquals("USD", source.inserted?.currency)
        assertEquals("user-1", source.inserted?.userId)
        assertEquals(100.0, result.getOrThrow().openingBalance, 1e-9)
    }

    @Test
    fun `update normalises input and rejects unknown accounts`() = runBlocking {
        val source = FakeSource(rows = listOf(row()))
        val repo = AccountsRepository(source) { "user-1" }

        assertTrue(repo.update("missing", AccountInput("Renamed", "savings", "inr", 10.0)).isFailure)
        assertNull(source.updated)

        val result = repo.update("a1", AccountInput("  Renamed ", "savings", "inr", 10.0, institution = " HDFC "))
        assertTrue(result.isSuccess)
        assertEquals("Renamed", source.updated?.name)
        assertEquals("INR", source.updated?.currency)
        assertEquals("Renamed", result.getOrThrow().name)
    }

    @Test
    fun `account input validation matches the canonical type list`() {
        assertNull(validateAccountInput("Cash", "cash", "INR"))
        assertEquals("Name is required", validateAccountInput(" ", "cash", "INR"))
        assertEquals("Choose a valid account type", validateAccountInput("Cash", "unknown", "INR"))
        assertEquals("Currency must be a 3-letter code", validateAccountInput("Cash", "cash", "IN"))
    }
}
