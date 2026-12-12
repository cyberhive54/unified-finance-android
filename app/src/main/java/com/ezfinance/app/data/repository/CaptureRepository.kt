package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.capture.ParsedCapture
import com.ezfinance.app.data.capture.applyRules
import com.ezfinance.app.data.capture.capturedDate
import com.ezfinance.app.data.capture.dedupHash
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CapturedFields
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.CapturedParsedUpdate
import com.ezfinance.app.data.model.CapturedStatusUpdate
import com.ezfinance.app.data.model.fieldsFromJson
import com.ezfinance.app.data.model.toJson
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import java.time.Instant

data class CapturedItem(
    val row: CapturedItemRow,
    val fields: CapturedFields,
)

fun toCapturedItem(row: CapturedItemRow): CapturedItem =
    CapturedItem(row = row, fields = fieldsFromJson(row.parsed))

/** Account inference: last-4 match on name/institution, else the most-used (first) account. */
fun inferAccount(last4: String?, accounts: List<AccountRow>): AccountRow? {
    if (accounts.isEmpty()) return null
    if (last4 != null) {
        accounts.firstOrNull {
            last4 in it.name || (it.institution?.contains(last4) == true)
        }?.let { return it }
    }
    return accounts.first()
}

interface CaptureDataSource {
    suspend fun listItems(userId: String, status: String): List<CapturedItemRow>
    suspend fun listDetected(userId: String): List<CapturedItemRow>
    suspend fun insertItem(row: CapturedItemRow)
    suspend fun updateStatus(userId: String, id: String, update: CapturedStatusUpdate)
    suspend fun updateParsed(userId: String, id: String, update: CapturedParsedUpdate)
    suspend fun listRules(userId: String): List<CaptureRuleRow>
    suspend fun upsertRule(row: CaptureRuleRow)
}

class SupabaseCaptureDataSource : CaptureDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listItems(userId: String, status: String): List<CapturedItemRow> =
        postgrest["captured_items"].select {
            filter {
                eq("user_id", userId)
                eq("status", status)
            }
            order("captured_at", Order.DESCENDING)
            limit(200)
        }.decodeList()

    override suspend fun listDetected(userId: String): List<CapturedItemRow> =
        postgrest["captured_items"].select {
            filter {
                eq("user_id", userId)
                eq("status", "detected")
            }
        }.decodeList()

    override suspend fun insertItem(row: CapturedItemRow) {
        // Unique (user_id, dedup_hash): replays from queue/backfill are ignored server-side.
        postgrest["captured_items"].upsert(row) {
            onConflict = "user_id,dedup_hash"
            ignoreDuplicates = true
        }
    }

    override suspend fun updateStatus(userId: String, id: String, update: CapturedStatusUpdate) {
        postgrest["captured_items"].update(update) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
    }

    override suspend fun updateParsed(userId: String, id: String, update: CapturedParsedUpdate) {
        postgrest["captured_items"].update(update) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
    }

    override suspend fun listRules(userId: String): List<CaptureRuleRow> =
        postgrest["capture_rules"].select {
            filter { eq("user_id", userId) }
        }.decodeList()

    override suspend fun upsertRule(row: CaptureRuleRow) {
        postgrest["capture_rules"].upsert(row) {
            onConflict = "user_id,merchant_keyword"
        }
    }
}

class CaptureRepository(
    private val source: CaptureDataSource = SupabaseCaptureDataSource(),
    private val transactions: TransactionsRepository = TransactionsRepository(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to use Inbox")
    },
) {
    suspend fun load(status: String): Result<List<CapturedItem>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "capture:$uid:$status") { loadUncached(status) }
    }

    private suspend fun loadUncached(status: String): Result<List<CapturedItem>> = runCatching {
        val userId = userIdProvider()
        val rules = runCatching { source.listRules(userId) }.getOrDefault(emptyList())
        val parsedRules = rules.map {
            com.ezfinance.app.data.capture.CaptureRule(it.merchantKeyword, it.category, it.accountId)
        }
        // Dedup layer 3: flag (never block) when a live ledger entry already
        // carries the same amount on the same date.
        val existingAmounts = if (status == "detected") {
            runCatching {
                transactions.load().getOrThrow().items.map { it.amount to it.date }.toSet()
            }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        val mapped = source.listItems(userId, status).map { row ->
            val base = toCapturedItem(row)
            val item = if (status == "detected" && (base.fields.amount to row.capturedAt.take(10)) in existingAmounts) {
                base.copy(row = base.row.copy(possibleDuplicate = true))
            } else {
                base
            }
            val parsed = applyRules(
                ParsedCapture(
                    amount = item.fields.amount,
                    direction = item.fields.direction,
                    merchant = item.fields.merchant,
                    accountLast4 = item.fields.accountLast4,
                    currency = item.fields.currency,
                    ref = item.fields.ref,
                    categoryHint = item.fields.categoryHint,
                ),
                parsedRules,
            )
            item.copy(
                fields = item.fields.copy(
                    categoryHint = parsed.categoryHint ?: item.fields.categoryHint,
                ),
            )
        }
        // Dedup layer 2: a scan and an SMS/notification capture of the same payment
        // reconcile (amount + ±5min + merchant similarity) -> both flagged possible duplicate.
        if (status != "detected" || mapped.size < 2) return@runCatching mapped
        fun epochOf(item: CapturedItem): Long =
            runCatching { Instant.parse(item.row.capturedAt).toEpochMilli() }.getOrDefault(0L)
        fun asParsed(item: CapturedItem) = ParsedCapture(
            amount = item.fields.amount,
            direction = item.fields.direction,
            merchant = item.fields.merchant,
        )
        mapped.mapIndexed { index, item ->
            val duplicate = mapped.indices.any { other ->
                other != index &&
                    com.ezfinance.app.data.capture.reconciles(
                        asParsed(item), epochOf(item),
                        asParsed(mapped[other]), epochOf(mapped[other]),
                    )
            }
            if (duplicate && !item.row.possibleDuplicate) {
                item.copy(row = item.row.copy(possibleDuplicate = true))
            } else {
                item
            }
        }
    }

    suspend fun detectedCount(): Int =
        runCatching { source.listDetected(userIdProvider()).size }.getOrDefault(0)

    /** Apply Munim-enhanced fields to a still-detected item (re-confirm required before adding). */
    suspend fun updateDetectedFields(id: String, fields: CapturedFields, confidence: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.updateParsed(userIdProvider(), id, CapturedParsedUpdate(fields.toJson(), confidence))
    }

    /** Stage one parsed capture. Duplicate hashes are ignored by the unique constraint. */
    suspend fun stage(
        sourceName: String,
        sender: String,
        body: String,
        timestampEpochMs: Long,
        parsed: ParsedCapture,
        thumbPath: String? = null,
        originalPath: String? = null,
        dateIso: String? = null,
    ): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val capturedAt = dateIso?.let { iso ->
            runCatching {
                java.time.LocalDate.parse(iso)
                    .atStartOfDay(java.time.ZoneId.systemDefault())
                    .toInstant()
                    .toString()
            }.getOrDefault(Instant.ofEpochMilli(timestampEpochMs).toString())
        } ?: Instant.ofEpochMilli(timestampEpochMs).toString()
        source.insertItem(
            CapturedItemRow(
                userId = userId,
                dedupHash = dedupHash(sender, body, timestampEpochMs),
                source = sourceName,
                sender = sender,
                capturedAt = capturedAt,
                rawBody = body,
                parsed = CapturedFields(
                    amount = parsed.amount,
                    direction = parsed.direction,
                    merchant = parsed.merchant,
                    accountLast4 = parsed.accountLast4,
                    currency = parsed.currency,
                    ref = parsed.ref,
                    categoryHint = parsed.categoryHint,
                    dateStr = dateIso,
                    thumbPath = thumbPath,
                    originalPath = originalPath,
                ).toJson(),
                confidence = parsed.confidence,
                status = "detected",
            ),
        )
    }

    /**
     * Post a detected item through the ordinary transaction path (same validators
     * and FX snapshot rules as manual entry), then mark it added and purge the
     * raw body. Returns the created transaction id.
     */
    suspend fun add(item: CapturedItem, accountId: String, category: String?, direction: String, amount: Double, date: String): Result<String> = runCatching {
        RepoCache.invalidateAll()
        val description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment"
        val notes = buildList {
            category?.takeIf { it.isNotBlank() }?.let { add("AutoCapture category: $it") }
            item.fields.ref?.let { add("Ref: $it") }
        }.joinToString(" · ").ifBlank { null }
        val created = transactions.create(
            TransactionInput(
                description = description,
                amount = amount,
                direction = if (direction == "credit") "in" else "out",
                date = date,
                accountId = accountId,
                categoryId = null,
                notes = notes,
            ),
        ).getOrThrow()
        val userId = userIdProvider()
        source.updateStatus(
            userId,
            item.row.id,
            CapturedStatusUpdate(status = "added", linkedTransactionId = created.id, rawBody = null),
        )
        // Learned mapping: an edited category becomes a merchant rule for next time.
        val merchant = item.fields.merchant?.trim()?.lowercase().orEmpty()
        if (merchant.isNotBlank() && category != null && category != item.fields.categoryHint) {
            runCatching {
                source.upsertRule(
                    CaptureRuleRow(
                        userId = userId,
                        merchantKeyword = merchant,
                        category = category,
                        accountId = accountId,
                    ),
                )
            }
        }
        created.id
    }

    suspend fun dismiss(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.updateStatus(
            userIdProvider(),
            id,
            CapturedStatusUpdate(status = "dismissed", rawBody = null),
        )
    }

    fun todayFor(timestampEpochMs: Long): String = capturedDate(timestampEpochMs)
}
