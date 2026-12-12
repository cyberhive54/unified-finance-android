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
import com.ezfinance.app.data.model.TransferPairUpdate
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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

    override suspend fun listEntries(userId: String): List<TransactionRow> = fetchAllPages { from, to -> postgrest["ledger_entries"]
        .select {

            filter {
                eq("user_id", userId)
                eq("source", "personal")
            }
            order("created_at", Order.DESCENDING)
            range(from, to)
        }.decodeList<TransactionRow>() }

    override suspend fun listAccounts(userId: String): List<AccountRow> = fetchAllPages { from, to -> postgrest["money_accounts"]
        .select {

            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
            range(from, to)
        }.decodeList<AccountRow>() }

    override suspend fun listCategories(userId: String): List<CategoryRow> = fetchAllPages { from, to -> postgrest["categories"]
        .select {

            filter {
                eq("user_id", userId)
                eq("is_active", true)
            }
            order("name", Order.ASCENDING)
            range(from, to)
        }.decodeList<CategoryRow>() }

    override suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow> =
        fetchRateRows(postgrest, userId, currency, date)

    override suspend fun listAttachmentRefs(userId: String): List<AttachmentRefRow> =
        fetchAllPages { from, to -> postgrest["attachments"].select {

            filter {
                eq("user_id", userId)
                eq("entity_type", "transaction")
            }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<AttachmentRefRow>() }

    override suspend fun insertEntry(row: TransactionInsert): TransactionRow = postgrest["ledger_entries"]
        .insert(row) { select() }
        .decodeSingle<TransactionRow>()
}

/** Pure helpers: no Android or network dependency, hence JVM-unit-testable. */

/**
 * Latest stored rows for [currency] in BOTH orientations (audit C1): the shared
 * `exchange_rates` table holds Frankfurter rows as USD->CUR (web parity) and
 * manual rows as CUR->USD. Consumers needing CUR->USD must accept either.
 */
internal suspend fun fetchRateRows(
    postgrest: io.github.jan.supabase.postgrest.Postgrest,
    userId: String,
    currency: String,
    date: String,
): List<ExchangeRateRow> {
    if (currency == "USD") return emptyList()
    suspend fun latest(from: String, to: String): List<ExchangeRateRow> =
        postgrest["exchange_rates"].select {
            filter {
                eq("user_id", userId)
                eq("from_currency", from)
                eq("to_currency", to)
                lte("as_of", date)
            }
            order("as_of", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(1)
        }.decodeList<ExchangeRateRow>()
    return latest(currency, "USD") + latest("USD", currency)
}

/**
 * Rate to USD for [currency] (audit C1): accepts CUR->USD rows directly and
 * USD->CUR rows inverted. Manual rows win over provider rows regardless of
 * date (web resolver parity); within a source, the latest `as_of` wins.
 */
fun pickRate(rows: List<ExchangeRateRow>, currency: String): Double? {
    if (currency == "USD") return 1.0
    val converted = rows.mapNotNull { row ->
        val rateToUsd = when {
            row.fromCurrency == currency && row.toCurrency == "USD" -> row.rate
            row.fromCurrency == "USD" && row.toCurrency == currency ->
                if (row.rate > 0.0) 1.0 / row.rate else null
            else -> null
        } ?: return@mapNotNull null
        row to rateToUsd
    }
    return converted
        .maxWithOrNull(compareBy<Pair<ExchangeRateRow, Double>> { it.first.source == "manual" }.thenBy { it.first.asOf })
        ?.second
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

fun validateTransactionInput(
    description: String,
    amount: Double,
    accountId: String,
    date: String,
    direction: String = "out",
): String? = when {
    description.isBlank() -> "Description is required"
    direction !in setOf("in", "out") -> "Choose income or expense"
    amount <= 0.0 -> "Amount must be greater than zero"
    accountId.isBlank() -> "Choose an account"
    date.isBlank() -> "Choose a date"
    else -> null
}

data class TransferInput(
    val amount: Double,
    val fromAccountId: String,
    val toAccountId: String,
    val date: String,
    val description: String,
    val notes: String? = null,
)

fun validateTransferInput(
    amount: Double,
    fromAccountId: String,
    toAccountId: String,
    date: String,
    description: String,
): String? = when {
    amount <= 0.0 -> "Amount must be greater than zero"
    fromAccountId.isBlank() || toAccountId.isBlank() -> "Choose both accounts"
    fromAccountId == toAccountId -> "From and to accounts must differ"
    date.isBlank() -> "Choose a date"
    description.isBlank() -> "Description is required"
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
        validateTransactionInput(input.description, input.amount, input.accountId, input.date, input.direction)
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

    /**
     * Own-account transfer as ONE transaction: a linked out/in pair
     * (`transfer_pair_id` both ways + `metadata.transfer=true`, the canonical
     * markers read-side analytics already understands). No gain/loss recorded.
     */
    suspend fun createTransfer(input: TransferInput): Result<List<String>> = runCatching {
        RepoCache.invalidateAll()
        validateTransferInput(input.amount, input.fromAccountId, input.toAccountId, input.date, input.description)
            ?.let { error(it) }
        val userId = userIdProvider()
        val accounts = source.listAccounts(userId)
        val from = accounts.firstOrNull { it.id == input.fromAccountId } ?: error("Choose an account you own")
        val to = accounts.firstOrNull { it.id == input.toAccountId } ?: error("Choose an account you own")
        val fromRate = pickRate(source.listRates(userId, from.currency, input.date), from.currency)
            ?: error("No exchange rate is available for ${from.currency} on ${input.date}")
        val toRate = pickRate(source.listRates(userId, to.currency, input.date), to.currency)
            ?: error("No exchange rate is available for ${to.currency} on ${input.date}")
        val marker = buildJsonObject { put("transfer", JsonPrimitive(true)) }
        val description = input.description.trim()
        val notes = input.notes?.takeIf { it.isNotBlank() }
        val outRow = source.insertEntry(
            TransactionInsert(
                userId = userId, amount = input.amount, direction = "out",
                currency = from.currency, fxRateToUsd = fromRate, date = input.date,
                description = description, notes = notes, accountId = from.id, metadata = marker,
            ),
        )
        val inRow = source.insertEntry(
            TransactionInsert(
                userId = userId, amount = input.amount, direction = "in",
                currency = to.currency, fxRateToUsd = toRate, date = input.date,
                description = description, notes = notes, accountId = to.id,
                transferPairId = outRow.id, metadata = marker,
            ),
        )
        SupabaseProvider.client.postgrest["ledger_entries"].update(TransferPairUpdate(inRow.id)) {
            filter {
                eq("user_id", userId)
                eq("id", outRow.id)
            }
        }
        listOf(outRow.id, inRow.id)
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
        RepoCache.invalidateAll()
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
        validateTransactionInput(input.description, input.amount, input.accountId, input.date, input.direction)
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
