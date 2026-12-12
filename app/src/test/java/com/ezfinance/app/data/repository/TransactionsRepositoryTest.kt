package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AttachmentRefRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.feature.transactions.TransactionsUiState
import com.ezfinance.app.ui.feature.transactions.visibleFor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTransactionsSource(
    private val entries: List<TransactionRow> = emptyList(),
    private val accounts: List<AccountRow> = emptyList(),
    private val categories: List<CategoryRow> = emptyList(),
    private val rates: List<ExchangeRateRow> = emptyList(),
    private val attachments: List<AttachmentRefRow> = emptyList(),
) : TransactionsDataSource {
    var inserted: TransactionInsert? = null
        private set

    override suspend fun listEntries(userId: String) = entries
    override suspend fun listAccounts(userId: String) = accounts
    override suspend fun listCategories(userId: String) = categories
    override suspend fun listRates(userId: String, currency: String, date: String) =
        rates.filter { it.fromCurrency == currency }

    override suspend fun listAttachmentRefs(userId: String) = attachments

    override suspend fun insertEntry(row: TransactionInsert): TransactionRow {
        inserted = row
        return TransactionRow(
            id = "new-entry",
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            categoryId = row.categoryId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
        )
    }
}

private fun entry(
    id: String,
    description: String,
    direction: String = "out",
    accountId: String = "a1",
    categoryId: String? = null,
    date: String = "2026-01-15",
    amount: Double = 50.0,
    deleted: String? = null,
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = "personal",
    accountId = accountId,
    categoryId = categoryId,
    currency = "USD",
    date = date,
    description = description,
    deletedAt = deleted,
)

private fun items(vararg rows: TransactionRow) = buildTransactionItems(rows.toList(), emptyList())

private fun account(id: String = "a1", currency: String = "USD") = AccountRow(
    id = id,
    userId = "user-1",
    name = "Checking",
    type = "checking",
    currency = currency,
    openingBalance = 0.0,
)

class TransactionsRepositoryTest {

    @Test
    fun `build items ignores soft deleted rows and marks attachments`() {
        val items = buildTransactionItems(
            listOf(entry("live", "Coffee"), entry("gone", "Old", deleted = "2026-02-01T00:00:00Z")),
            listOf(AttachmentRefRow("live")),
        )
        assertEquals(1, items.size)
        assertEquals("Coffee", items.first().description)
        assertTrue(items.first().hasAttachment)
    }

    @Test
    fun `filters combine search direction account category and date range`() {
        val rows = items(
            entry("1", "Salary", "in", "a1", date = "2026-01-01", amount = 2000.0),
            entry("2", "Groceries", "out", "a1", "food", "2026-01-15", 60.0),
            entry("3", "Groceries", "out", "a2", "food", "2026-02-02", 40.0),
        )
        assertEquals(2, filterTransactions(rows, "grocer", "out", null, null, null, null).size)
        assertEquals(1, filterTransactions(rows, "", "out", "a1", null, null, null).size)
        assertEquals(1, filterTransactions(rows, "", "in", null, null, "2026-01-01", "2026-01-31").size)
        assertTrue(filterTransactions(rows, "", "out", "a1", "food", "2026-02-01", null).isEmpty())
    }

    @Test
    fun `view model filter projection uses the same pure function`() {
        val state = TransactionsUiState(allItems = items(entry("1", "Rent"), entry("2", "Pay", "in")))
        assertEquals(2, visibleFor(state).size)
        assertEquals(1, visibleFor(state.copy(direction = "in", query = "pay")).size)
    }

    @Test
    fun `rate picker uses the latest stored snapshot and USD base`() {
        val rows = listOf(
            ExchangeRateRow("INR", "USD", 81.0, "2025-12-01"),
            ExchangeRateRow("INR", "USD", 83.0, "2026-01-10"),
        )
        assertEquals(1.0, pickRate(emptyList(), "USD"))
        assertEquals(83.0, pickRate(rows, "INR")!!, 1e-9)
        assertNull(pickRate(emptyList(), "INR"))
    }

    @Test
    fun `rate picker inverts USD-base Frankfurter rows and prefers manual (audit C1)`() {
        val frankfurter = listOf(
            ExchangeRateRow("USD", "INR", 83.2, "2026-01-10", source = "frankfurter"),
        )
        assertEquals(1.0 / 83.2, pickRate(frankfurter, "INR")!!, 1e-12)
        // Manual CUR->USD row wins over a NEWER Frankfurter USD->CUR row.
        val mixed = frankfurter + ExchangeRateRow("INR", "USD", 0.0125, "2026-01-01", source = "manual")
        assertEquals(0.0125, pickRate(mixed, "INR")!!, 1e-12)
        // Zero/negative provider rates never invert.
        assertNull(pickRate(listOf(ExchangeRateRow("USD", "INR", 0.0, "2026-01-10")), "INR"))
    }

    @Test
    fun `load combines entries accounts and categories`() = runBlocking {
        val snapshot = TransactionsRepository(
            FakeTransactionsSource(
                entries = listOf(entry("1", "Coffee")),
                accounts = listOf(account()),
                categories = listOf(CategoryRow("c1", "Food")),
                attachments = listOf(AttachmentRefRow("1")),
            ),
        ) { "user-1" }.load().getOrThrow()

        assertEquals(1, snapshot.items.size)
        assertTrue(snapshot.items.first().hasAttachment)
        assertEquals("Checking", snapshot.accounts.first().name)
        assertEquals("Food", snapshot.categories.first().name)
    }

    @Test
    fun `create uses account currency and stored rate with no silent fallback`() = runBlocking {
        val rows = listOf(ExchangeRateRow("INR", "USD", 83.0, "2026-01-01"))
        val source = FakeTransactionsSource(accounts = listOf(account(currency = "INR")), rates = rows)
        val repo = TransactionsRepository(source) { "user-1" }

        val created = repo.create(
            TransactionInput("Groceries", 830.0, "out", "2026-01-15", "a1", "c1"),
        ).getOrThrow()
        assertEquals("INR", created.currency)
        assertEquals(83.0, source.inserted?.fxRateToUsd!!, 1e-9)
        assertEquals("Groceries", source.inserted?.description)

        val missingRate = TransactionsRepository(FakeTransactionsSource(accounts = listOf(account(currency = "EUR")))) { "user-1" }
        assertTrue(
            missingRate.create(
                TransactionInput("Coffee", 5.0, "out", "2026-01-15", "a1", null),
            ).isFailure,
        )
    }

    @Test
    fun `transaction input validation rejects bad forms`() {
        assertNull(validateTransactionInput("Coffee", 5.0, "a1", "2026-01-15"))
        assertEquals("Description is required", validateTransactionInput("", 5.0, "a1", "2026-01-15"))
        assertEquals("Amount must be greater than zero", validateTransactionInput("Coffee", 0.0, "a1", "2026-01-15"))
        assertEquals("Choose an account", validateTransactionInput("Coffee", 5.0, "", "2026-01-15"))
    }
}
