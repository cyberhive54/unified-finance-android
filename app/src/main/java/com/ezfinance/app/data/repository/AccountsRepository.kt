package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.LedgerEntryRow
import com.ezfinance.app.domain.BalanceEngine
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order

data class Account(
    val id: String,
    val name: String,
    val type: String,
    val currency: String,
    val openingBalance: Double,
    val balance: Double,
    val institution: String?,
    val isActive: Boolean,
    /** Last-4 digits saved in notes ("Card ··4821" convention) for capture matching. */
    val last4: String? = null,
    /** Raw notes (added for Munim edit_account merges; null when unset). */
    val notes: String? = null,
)

data class AccountsSnapshot(
    val accounts: List<Account>,
    val totalByCurrency: Map<String, Double>,
)

/** Seam for JVM tests; the real source is RLS-scoped through the signed-in user. */
interface AccountsDataSource {
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow>
    suspend fun createAccount(row: AccountInsert): AccountRow
    suspend fun updateAccount(userId: String, id: String, row: com.ezfinance.app.data.model.AccountUpdate): AccountRow
}

class SupabaseAccountsDataSource : AccountsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listAccounts(userId: String): List<AccountRow> = fetchAllPages { from, to -> postgrest["money_accounts"]
        .select {

            filter { eq("user_id", userId) }
            order("created_at", Order.ASCENDING)
            range(from, to)
        }.decodeList<AccountRow>() }

    override suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow> = fetchAllPages { from, to -> postgrest["ledger_entries"]
        .select {

            filter {
                eq("user_id", userId)
                eq("source", "personal")
            }
            order("date", Order.DESCENDING)
            range(from, to)
        }.decodeList<LedgerEntryRow>() }

    override suspend fun createAccount(row: AccountInsert): AccountRow = postgrest["money_accounts"]
        .insert(row) { select() }
        .decodeSingle<AccountRow>()

    override suspend fun updateAccount(
        userId: String,
        id: String,
        row: com.ezfinance.app.data.model.AccountUpdate,
    ): AccountRow = postgrest["money_accounts"]
        .update(row) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
        .decodeSingle<AccountRow>()
}

data class AccountInput(
    val name: String,
    val type: String,
    val currency: String,
    val openingBalance: Double,
    val institution: String? = null,
    val notes: String? = null,
)

private val ACCOUNT_TYPES = setOf("checking", "savings", "cash", "credit", "investment", "other")

fun validateAccountInput(name: String, type: String, currency: String): String? = when {
    name.isBlank() -> "Name is required"
    name.length > 80 -> "Name must be 80 characters or fewer"
    type !in ACCOUNT_TYPES -> "Choose a valid account type"
    currency.isBlank() || currency.length !in 3..3 -> "Currency must be a 3-letter code"
    else -> null
}

/** Pure projection used by both the app and the repository unit tests. */
fun buildAccountsSnapshot(rows: List<AccountRow>, entries: List<LedgerEntryRow>): AccountsSnapshot {
    val domainEntries = entries.map { it.toDomain() }
    val accounts = rows.map { row ->
        Account(
            id = row.id,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            balance = BalanceEngine.computeAccountBalance(
                domainEntries.filter { it.currency == row.currency },
                row.id,
                row.openingBalance,
            ),
            institution = row.institution,
            isActive = row.isActive,
            last4 = Regex("\\d{4,}").find(row.notes.orEmpty())?.value?.takeLast(4),
        notes = row.notes,
        )
    }
    return AccountsSnapshot(
        accounts = accounts,
        totalByCurrency = accounts.groupBy { it.currency }
            .mapValues { (_, list) -> list.fold(0.0) { sum, account -> sum + account.balance } },
    )
}

class AccountsRepository(
    private val source: AccountsDataSource = SupabaseAccountsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage accounts")
    },
) {

    private fun userId(): String = userIdProvider()

    suspend fun load(): Result<AccountsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "accounts:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<AccountsSnapshot> = runCatching {
        val id = userId()
        buildAccountsSnapshot(source.listAccounts(id), source.listPersonalEntries(id))
    }

    suspend fun create(input: AccountInput): Result<Account> = runCatching {
        RepoCache.invalidateAll()
        validateAccountInput(input.name, input.type, input.currency)?.let { error(it) }
        val row = source.createAccount(
            AccountInsert(
                userId = userId(),
                name = input.name.trim(),
                type = input.type,
                currency = input.currency.trim().uppercase(),
                openingBalance = input.openingBalance,
                institution = input.institution?.takeIf { it.isNotBlank() },
                notes = input.notes?.takeIf { it.isNotBlank() },
            ),
        )
        buildAccountsSnapshot(listOf(row), emptyList()).accounts.first()
    }

    /** Full-row edit through the same validators as [create] (Munim edit_account parity). */
    suspend fun update(id: String, input: AccountInput): Result<Account> = runCatching {
        RepoCache.invalidateAll()
        validateAccountInput(input.name, input.type, input.currency)?.let { error(it) }
        val userId = userId()
        val existing = source.listAccounts(userId).firstOrNull { it.id == id }
            ?: error("Account not found")
        val row = source.updateAccount(
            userId,
            id,
            com.ezfinance.app.data.model.AccountUpdate(
                name = input.name.trim(),
                type = input.type,
                currency = input.currency.trim().uppercase(),
                openingBalance = input.openingBalance,
                institution = input.institution?.takeIf { it.isNotBlank() },
                notes = input.notes?.takeIf { it.isNotBlank() },
                updatedAt = java.time.Instant.now().toString(),
            ),
        )
        buildAccountsSnapshot(listOf(row), emptyList()).accounts.first()
    }
}
