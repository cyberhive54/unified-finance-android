package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AttachmentRefRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.DeletedAtUpdate
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order

data class TransactionItem(
    val id: String,
    val description: String,
    val amount: Double,
    val direction: String,
    val currency: String,
    val date: String,
    val accountId: String?,
    val categoryId: String?,
    val hasAttachment: Boolean,
    val fxRateToUsd: Double,
)

data class TransactionsSnapshot(
    val items: List<TransactionItem>,
    val accounts: List<AccountRow>,
    val categories: List<CategoryRow>,
)

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface TransactionsDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow>
    suspend fun listAttachmentRefs(userId: String): List<AttachmentRefRow>
    suspend fun insertEntry(row: TransactionInsert): TransactionRow
}

class SupabaseTransactionsDataSource : TransactionsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listEntries(userId: String): List<TransactionRow> = postgrest["ledger_entries"]
        .select {
            filter {
                eq("user_id", userId)
                eq("source", "personal")
            }
            order("created_at", Order.DESCENDING)
        }.decodeList<TransactionRow>()

    override suspend fun listAccounts(userId: String): List<AccountRow> = postgrest["money_accounts"]
        .select {
            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
        }.decodeList<AccountRow>()

    override suspend fun listCategories(userId: String): List<CategoryRow> = postgrest["categories"]
        .select {
            filter {
                eq("user_id", userId)
                eq("is_active", true)
            }
            order("name", Order.ASCENDING)
        }.decodeList<CategoryRow>()

    override suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow> =
        postgrest["exchange_rates"].select {
            filter {
                eq("user_id", userId)
                eq("from_currency", currency)
                eq("to_currency", "USD")
                lte("as_of", date)
            }
            order("as_of", Order.DESCENDING)
            limit(1)
        }.decodeList<ExchangeRateRow>()

    override suspend fun listAttachmentRefs(userId: String): List<AttachmentRefRow> =
        postgrest["attachments"].select {
            filter {
                eq("user_id", userId)
                eq("entity_type", "transaction")
            }
        }.decodeList<AttachmentRefRow>()

    override suspend fun insertEntry(row: TransactionInsert): TransactionRow = postgrest["ledger_entries"]
        .insert(row) { select() }
        .decodeSingle<TransactionRow>()
}

/** Pure helpers: no Android or network dependency, hence JVM-unit-testable. */

fun pickRate(rows: List<ExchangeRateRow>, currency: String): Double? {
    if (currency == "USD") return 1.0
    return rows.filter { it.fromCurrency == currency && it.toCurrency == "USD" }
        .maxByOrNull { it.asOf }?.rate
}

fun buildTransactionItems(rows: List<TransactionRow>, attachmentRefs: List<AttachmentRefRow>): List<TransactionItem> {
    val attached = attachmentRefs.mapNotNull { it.entityId }.toSet()
    return rows.filter { it.deletedAt == null }.map { row ->
        TransactionItem(
            id = row.id,
            description = row.description.ifBlank { row.notes ?: "Transaction" },
            amount = row.amount,
            direction = row.direction,
            currency = row.currency,
            date = row.date,
            accountId = row.accountId,
            categoryId = row.categoryId,
            hasAttachment = row.id in attached,
            fxRateToUsd = row.fxRateToUsd,
        )
    }
}

fun filterTransactions(
    items: List<TransactionItem>,
    query: String,
    direction: String,
    accountId: String?,
    categoryId: String?,
    fromDate: String?,
    toDate: String?,
): List<TransactionItem> {
    val needle = query.trim().lowercase()
    return items.filter { item ->
        (needle.isEmpty() || item.description.lowercase().contains(needle)) &&
            (direction == "all" || item.direction == direction) &&
            (accountId.isNullOrBlank() || item.accountId == accountId) &&
            (categoryId.isNullOrBlank() || item.categoryId == categoryId) &&
            (fromDate.isNullOrBlank() || item.date >= fromDate) &&
            (toDate.isNullOrBlank() || item.date <= toDate)
    }
}

data class TransactionInput(
    val description: String,
    val amount: Double,
    val direction: String,
    val date: String,
    val accountId: String,
    val categoryId: String?,
    val notes: String? = null,
)

fun validateTransactionInput(description: String, amount: Double, accountId: String, date: String): String? = when {
    description.isBlank() -> "Description is required"
    amount <= 0.0 -> "Amount must be greater than zero"
    accountId.isBlank() -> "Choose an account"
    date.isBlank() -> "Choose a date"
    else -> null
}

class TransactionsRepository(
    private val source: TransactionsDataSource = SupabaseTransactionsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage transactions")
    },
) {

    suspend fun load(): Result<TransactionsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "transactions:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<TransactionsSnapshot> = runCatching {
        val id = userIdProvider()
        TransactionsSnapshot(
            items = buildTransactionItems(source.listEntries(id), source.listAttachmentRefs(id)),
            accounts = source.listAccounts(id),
            categories = source.listCategories(id),
        )
    }

    suspend fun create(input: TransactionInput): Result<TransactionItem> = runCatching {
        RepoCache.invalidateAll()
        validateTransactionInput(input.description, input.amount, input.accountId, input.date)
            ?.let { error(it) }
        val id = userIdProvider()
        val account = source.listAccounts(id).firstOrNull { it.id == input.accountId }
            ?: error("Choose an account you own")
        // No silent FX fallback: a non-USD entry needs a stored historical snapshot.
        val rate = pickRate(source.listRates(id, account.currency, input.date), account.currency)
            ?: error("No exchange rate is available for ${account.currency} on ${input.date}")
        val row = source.insertEntry(
            TransactionInsert(
                userId = id,
                amount = input.amount,
                direction = input.direction,
                currency = account.currency,
                fxRateToUsd = rate,
                date = input.date,
                description = input.description.trim(),
                notes = input.notes?.takeIf { it.isNotBlank() },
                accountId = input.accountId,
                categoryId = input.categoryId,
            ),
        )
        buildTransactionItems(listOf(row), emptyList()).first()
    }

    /** Soft delete (deleted_at) — the only delete path; used by Munim gated tools + undo. */
    suspend fun softDelete(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        SupabaseProvider.client.postgrest["ledger_entries"].update(
            DeletedAtUpdate(java.time.Instant.now().toString()),
        ) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
        Unit
    }

    suspend fun restore(id: String): Result<Unit> = runCatching {
        val userId = userIdProvider()
        SupabaseProvider.client.postgrest["ledger_entries"].update(DeletedAtUpdate(null)) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
        Unit
    }

    /** Full-row edit through the same validators/FX rules as [create]. */
    suspend fun update(id: String, input: TransactionInput): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        validateTransactionInput(input.description, input.amount, input.accountId, input.date)
            ?.let { error(it) }
        val userId = userIdProvider()
        val account = source.listAccounts(userId).firstOrNull { it.id == input.accountId }
            ?: error("Choose an account you own")
        val rate = pickRate(source.listRates(userId, account.currency, input.date), account.currency)
            ?: error("No exchange rate is available for ${account.currency} on ${input.date}")
        SupabaseProvider.client.postgrest["ledger_entries"].update(
            TransactionUpdate(
                amount = input.amount,
                direction = input.direction,
                accountId = input.accountId,
                categoryId = input.categoryId,
                currency = account.currency,
                fxRateToUsd = rate,
                date = input.date,
                description = input.description.trim(),
                notes = input.notes?.takeIf { it.isNotBlank() },
            ),
        ) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
        Unit
    }
}
