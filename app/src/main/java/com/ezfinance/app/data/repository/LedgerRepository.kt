package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.LedgerBillRefRow
import com.ezfinance.app.data.model.LedgerContactRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerSoftDeleteUpdate
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import com.ezfinance.app.domain.BalanceEngine
import com.ezfinance.app.domain.roundMoney
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.matchesDate
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

data class LedgerFilter(
    val query: String = "",
    val searchIn: String = "all",
    val type: String = "all",
    val contactId: String? = null,
    val range: FilterRange = FilterRange.None,
    val sort: String = "recent",
)

data class LedgerKpis(
    val owed: Map<String, Double>,
    val owe: Map<String, Double>,
    val net: Map<String, Double>,
    val entries: Int,
)

data class LedgerItem(
    val row: TransactionRow,
    val contactName: String,
    val running: Double,
    val hasBill: Boolean,
)

data class LedgerSnapshot(
    val items: List<LedgerItem>,
    val kpis: LedgerKpis,
    val contacts: List<LedgerContactRow>,
)

data class LedgerInput(
    val amount: Double,
    val direction: String,
    val contactId: String?,
    val date: String,
    val description: String,
    val notes: String? = null,
    /** Null = user's default currency (audit M1: ledger is no longer USD-hardcoded). */
    val currency: String? = null,
    /** Quick Add dependency (DB column existed; app never wrote it before). Null = unset. */
    val accountId: String? = null,
    val categoryId: String? = null,
)

data class AuditPayload(
    val kind: String,
    val summary: String,
    val entityType: String,
    val entityId: String?,
    val metadata: JsonObject,
)

fun labelForDirection(direction: String): String = if (direction == "in") "You Gave" else "You Got"

private fun liveLedger(rows: List<TransactionRow>) =
    rows.filter { it.source == "ledger" && it.deletedAt == null }

/** Canonical engine only; running balance includes the current row. */
fun runningBalances(rows: List<TransactionRow>): Map<String, Double> {
    val ordered = liveLedger(rows).sortedWith(compareBy<TransactionRow> { it.date }.thenBy { it.createdAt })
    var balance = 0.0
    val result = LinkedHashMap<String, Double>()
    for (row in ordered) {
        val rate = if (row.fxRateToUsd > 0) row.fxRateToUsd else 1.0
        // Audit M8: round at every fold step so running totals match KPI sums exactly.
        balance = roundMoney(balance + BalanceEngine.signedAmount(row.amount * rate, row.direction))
        result[row.id] = balance
    }
    return result
}

/** Positive contact balance = "You are owed"; negative = "You owe". Currencies never mix. */
fun ledgerKpis(rows: List<TransactionRow>): LedgerKpis {
    val live = liveLedger(rows)
    val owed = LinkedHashMap<String, Double>()
    val owe = LinkedHashMap<String, Double>()
    for (contactId in live.mapNotNull { it.contactId }.distinct()) {
        // Audit H4: net per currency, never blended under the first row's currency.
        for ((currency, contactRows) in live.filter { it.contactId == contactId }.groupBy { it.currency }) {
            val balance = BalanceEngine.computeContactBalance(contactRows.map { it.toLedgerEntry() }, contactId)
            if (balance == 0.0) continue
            if (balance > 0) owed[currency] = (owed[currency] ?: 0.0) + balance
            else owe[currency] = (owe[currency] ?: 0.0) + -balance
        }
    }
    val net = LinkedHashMap<String, Double>()
    (owed.keys + owe.keys).distinct().forEach { currency ->
        net[currency] = roundMoney((owed[currency] ?: 0.0) - (owe[currency] ?: 0.0))
    }
    return LedgerKpis(owed, owe, net, live.size)
}

/** Unified five presets arrive as a FilterRange; search/sort stay pure and JVM-testable. */
fun filterLedgerEntries(
    rows: List<TransactionRow>,
    contacts: List<LedgerContactRow>,
    filter: LedgerFilter,
): List<TransactionRow> {
    val names = contacts.associate { it.id to it.name }
    val needle = filter.query.trim().lowercase()
    val filtered = liveLedger(rows).filter { row ->
        val inRange = matchesDate(row.date, filter.range)
        val typeOk = filter.type == "all" || filter.type == row.direction
        val contactOk = filter.contactId.isNullOrBlank() || filter.contactId == row.contactId
        val searchOk = needle.isEmpty() || when (filter.searchIn) {
            "notes" -> row.notes.orEmpty().lowercase().contains(needle)
            "description" -> row.description.lowercase().contains(needle)
            "contacts" -> names[row.contactId].orEmpty().lowercase().contains(needle)
            "amount" -> row.amount.toString().contains(needle)
            else -> listOf(row.description, row.notes.orEmpty(), names[row.contactId].orEmpty())
                .any { it.lowercase().contains(needle) }
        }
        inRange && typeOk && contactOk && searchOk
    }
    return when (filter.sort) {
        "oldest" -> filtered.sortedWith(compareBy<TransactionRow> { it.date }.thenBy { it.createdAt })
        "highest" -> filtered.sortedByDescending { it.amount }
        "least" -> filtered.sortedBy { it.amount }
        "contact" -> filtered.sortedWith(
            compareBy<TransactionRow> { names[it.contactId].orEmpty().lowercase() }.thenByDescending { it.date },
        )
        else -> filtered.sortedWith(
            compareByDescending<TransactionRow> { it.date }.thenByDescending { it.createdAt },
        )
    }
}

/** One row for the whole bulk, entity_id null, ids + reason + timestamp in metadata. */
fun bulkDeleteAudit(ids: List<String>, reason: String, now: String) = AuditPayload(
    kind = "ledger_entries_deleted",
    summary = "${ids.size} ledger ${if (ids.size == 1) "entry" else "entries"} soft-deleted",
    entityType = "ledger",
    entityId = null,
    metadata = JsonObject(
        mapOf(
            "ids" to JsonArray(ids.map { JsonPrimitive(it) }),
            "reason" to JsonPrimitive(reason),
            "deleted_at" to JsonPrimitive(now),
        ),
    ),
)

fun validateLedgerInput(input: LedgerInput): String? = when {
    input.amount <= 0.0 -> "Amount must be greater than zero"
    input.direction !in setOf("in", "out") -> "Choose You Gave or You Got"
    input.date.isBlank() -> "Choose a date"
    else -> null
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface LedgerDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listContacts(userId: String): List<LedgerContactRow>
    suspend fun listBillRefs(userId: String): List<LedgerBillRefRow>
    suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow>
    suspend fun insertEntry(row: LedgerEntryInsert): TransactionRow
    suspend fun updateEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow
    suspend fun softDelete(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
}

class SupabaseLedgerDataSource : LedgerDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listEntries(userId: String) = fetchAllPages { from, to -> postgrest["ledger_entries"].select {

        filter {
            eq("user_id", userId)
            eq("source", "ledger")
        }
        order("date", Order.DESCENDING)
            range(from, to)
        }.decodeList<TransactionRow>() }

    override suspend fun listContacts(userId: String) = fetchAllPages { from, to -> postgrest["contacts"].select {

        filter { eq("user_id", userId) }
        order("name", Order.ASCENDING)
            range(from, to)
        }.decodeList<LedgerContactRow>() }

    override suspend fun listBillRefs(userId: String) = fetchAllPages { from, to -> postgrest["ledger_bills"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<LedgerBillRefRow>() }

    override suspend fun listRates(userId: String, currency: String, date: String) =
        fetchRateRows(postgrest, userId, currency, date)

    override suspend fun insertEntry(row: LedgerEntryInsert) = postgrest["ledger_entries"]
        .insert(row) { select() }
        .decodeSingle<TransactionRow>()

    override suspend fun updateEntry(userId: String, id: String, row: LedgerEntryUpdate) = postgrest["ledger_entries"]
        .update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<TransactionRow>()

    override suspend fun softDelete(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int =
        postgrest["ledger_entries"].update(row) {
            filter { isIn("id", ids.map { it as Any }); eq("user_id", userId) }
            select()
        }.decodeList<TransactionRow>().size

    override suspend fun insertActivity(row: ActivityInsert) = postgrest["activity"]
        .insert(row) { select() }
        .decodeSingle<ActivityInsert>()
}

class LedgerRepository(
    private val source: LedgerDataSource = SupabaseLedgerDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage the ledger")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val defaultCurrencyProvider: () -> String = { "USD" },
) {
    suspend fun load(): Result<LedgerSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "ledger:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<LedgerSnapshot> = runCatching {
        val userId = userIdProvider()
        val rows = source.listEntries(userId)
        val contacts = source.listContacts(userId)
        val names = contacts.associate { it.id to it.name }
        val billIds = source.listBillRefs(userId).mapNotNull { it.ledgerEntryId }.toSet()
        val running = runningBalances(rows)
        LedgerSnapshot(
            items = liveLedger(rows).map { row ->
                LedgerItem(row, names[row.contactId] ?: "Unspecified", running[row.id] ?: 0.0, row.id in billIds)
            },
            kpis = ledgerKpis(rows),
            contacts = contacts,
        )
    }

    suspend fun create(input: LedgerInput): Result<LedgerItem> = runCatching {
        RepoCache.invalidateAll()
        validateLedgerInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val currency = (input.currency?.takeIf { it.isNotBlank() } ?: defaultCurrencyProvider()).uppercase()
        val rate = pickRate(source.listRates(userId, currency, input.date), currency)
            ?: error("No exchange rate is available for $currency on ${input.date}")
        val created = source.insertEntry(
            LedgerEntryInsert(
                userId = userId,
                contactId = input.contactId?.takeIf { it.isNotBlank() },
                direction = input.direction,
                amount = input.amount,
                currency = currency,
                fxRateToUsd = rate,
                date = input.date,
                description = input.description.trim(),
                notes = input.notes?.takeIf { it.isNotBlank() },
                accountId = input.accountId?.takeIf { it.isNotBlank() },
                categoryId = input.categoryId?.takeIf { it.isNotBlank() },
            ),
        )
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "ledger_entry_created",
                summary = "${labelForDirection(input.direction)} ${input.amount}",
                entityId = created.id,
            ),
        )
        LedgerItem(created, "", runningBalances(listOf(created))[created.id] ?: 0.0, false)
    }

    suspend fun update(id: String, input: LedgerInput): Result<LedgerItem> = runCatching {
        RepoCache.invalidateAll()
        validateLedgerInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val existing = source.listEntries(userId).firstOrNull { it.id == id && it.deletedAt == null }
            ?: error("Ledger entry not found")
        val rate = pickRate(source.listRates(userId, existing.currency, input.date), existing.currency)
            ?: error("No exchange rate is available for ${existing.currency} on ${input.date}")
        val updated = source.updateEntry(
            userId,
            id,
            LedgerEntryUpdate(
                contactId = input.contactId?.takeIf { it.isNotBlank() },
                direction = input.direction,
                amount = input.amount,
                currency = existing.currency,
                fxRateToUsd = rate,
                date = input.date,
                description = input.description.trim(),
                notes = input.notes?.takeIf { it.isNotBlank() },
                accountId = input.accountId?.takeIf { it.isNotBlank() },
                categoryId = input.categoryId?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
            ),
        )
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "ledger_entry_updated",
                summary = "Updated a ledger entry",
                entityId = id,
            ),
        )
        LedgerItem(updated, "", runningBalances(listOf(updated))[updated.id] ?: 0.0, false)
    }

    /** No native confirmation: the caller passes an explicit reason; one audit row is written. */
    /** Undo counterpart of [softDelete] (Munim): clears deleted_at for the given entries. */
    suspend fun restore(ids: List<String>): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (ids.isEmpty()) return@runCatching
        val userId = userIdProvider()
        SupabaseProvider.client.postgrest["ledger_entries"].update(
            com.ezfinance.app.data.model.DeletedAtUpdate(null),
        ) {
            filter {
                eq("user_id", userId)
                isIn("id", ids.map { it as Any })
            }
        }
        Unit
    }

    suspend fun softDelete(ids: List<String>, reason: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (ids.isEmpty()) return@runCatching
        val userId = userIdProvider()
        val now = nowProvider()
        source.softDelete(userId, ids, LedgerSoftDeleteUpdate(now, now))
        val audit = bulkDeleteAudit(ids, reason, now)
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = audit.kind,
                summary = audit.summary,
                entityType = audit.entityType,
                entityId = audit.entityId,
                metadata = audit.metadata,
            ),
        )
    }
}
