package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.capture.ParsedCapture
import com.ezfinance.app.data.capture.accountLinkKey
import com.ezfinance.app.data.capture.applyRules
import com.ezfinance.app.data.capture.classifySender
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
    /** Opposite-direction pair with both accounts resolved — likely an own transfer (suggestion only). */
    val possibleTransfer: Boolean = false,
)

fun toCapturedItem(row: CapturedItemRow): CapturedItem =
    CapturedItem(row = row, fields = fieldsFromJson(row.parsed))

enum class StageKind { INSERTED, MERGED_BY_REF, DUPLICATE_IGNORED }

data class StageOutcome(val kind: StageKind)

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
        fetchAllPages { from, to -> postgrest["captured_items"].select {
            filter {
                eq("user_id", userId)
                eq("status", status)
            }
            order("captured_at", Order.DESCENDING)
            range(from, to)
        }.decodeList() }

    override suspend fun listDetected(userId: String): List<CapturedItemRow> =
        fetchAllPages { from, to -> postgrest["captured_items"].select {

            filter {
                eq("user_id", userId)
                eq("status", "detected")
            }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList() }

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
        fetchAllPages { from, to -> postgrest["capture_rules"].select {

            filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList() }

    override suspend fun upsertRule(row: CaptureRuleRow) {
        postgrest["capture_rules"].upsert(row) {
            onConflict = "user_id,merchant_keyword"
        }
    }
}

class CaptureRepository(
    private val source: CaptureDataSource = SupabaseCaptureDataSource(),
    private val transactions: TransactionsRepository = TransactionsRepository(),
    private val ledger: LedgerRepository = LedgerRepository(),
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
        val txSnapshot = if (status == "detected") {
            runCatching { transactions.load().getOrThrow() }.getOrNull()
        } else {
            null
        }
        val existingAmounts = txSnapshot?.items?.map { it.amount to it.date }?.toSet() ?: emptySet()
        // Refinement R1: learned bank+last4 -> account links live in capture_rules
        // under merchant_keyword "acct:<BANKKEY>:<last4>" (category null).
        val accountLinks = parsedRules
            .filter { it.merchantKeyword.startsWith("acct:") && it.accountId != null }
            .associate { it.merchantKeyword to it.accountId!! }
        val ledgerContacts = if (status == "detected") {
            runCatching { ledger.load().getOrThrow().contacts }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val mapped = source.listItems(userId, status).map { row ->
            val base = toCapturedItem(row)
            val item = if (status == "detected" && (base.fields.amount to row.capturedAt.take(10)) in existingAmounts) {
                base.copy(row = base.row.copy(possibleDuplicate = true))
            } else {
                base
            }
            // Audit M2: null amount stays amount-missing — never invent 0.0 to satisfy the parser type.
            val parsed = item.fields.amount?.let { amount ->
                applyRules(
                    ParsedCapture(
                        amount = amount,
                        direction = item.fields.direction,
                        merchant = item.fields.merchant,
                        accountLast4 = item.fields.accountLast4,
                        currency = item.fields.currency,
                        ref = item.fields.ref,
                        categoryHint = item.fields.categoryHint,
                    ),
                    parsedRules,
                )
            }
            // Refinement R1/R4: resolve suggested account (link > last-4+currency)
            // and strong contact match — suggestions only, review confirms.
            val bankKey = classifySender(row.sender, row.source).bankKey
            val resolvedAccountId = item.fields.suggestedAccountId
                ?: accountLinkKey(bankKey, item.fields.accountLast4)?.let { accountLinks[it] }
                ?: item.fields.accountLast4?.let { last4 ->
                    txSnapshot?.accounts?.firstOrNull { account ->
                        account.currency.equals(item.fields.currency, ignoreCase = true) &&
                            Regex("\\d{4,}").find(account.notes.orEmpty())?.value?.takeLast(4) == last4
                    }?.id
                }
            val resolvedContactId = item.fields.suggestedContactId
                ?: item.fields.merchant?.let { merchant ->
                    ledgerContacts.firstOrNull { it.name.equals(merchant.trim(), ignoreCase = true) }?.id
                }
            item.copy(
                fields = item.fields.copy(
                    categoryHint = parsed?.categoryHint ?: item.fields.categoryHint,
                    suggestedAccountId = resolvedAccountId,
                    suggestedContactId = resolvedContactId,
                ),
            )
        }
        // Dedup layer 2: a scan and an SMS/notification capture of the same payment
        // reconcile (amount + ±5min + merchant similarity) -> both flagged possible duplicate.
        if (status != "detected" || mapped.size < 2) return@runCatching mapped
        fun epochOf(item: CapturedItem): Long =
            runCatching { Instant.parse(item.row.capturedAt).toEpochMilli() }.getOrDefault(0L)
        fun asParsed(item: CapturedItem): ParsedCapture? = item.fields.amount?.let { amount ->
            ParsedCapture(
                amount = amount,
                direction = item.fields.direction,
                merchant = item.fields.merchant,
            )
        }
        val flagged = mapped.mapIndexed { index, item ->
            val self = asParsed(item)
            val duplicate = self != null && mapped.indices.any { other ->
                val otherParsed = asParsed(mapped[other])
                other != index && otherParsed != null &&
                    com.ezfinance.app.data.capture.reconciles(
                        self, epochOf(item),
                        otherParsed, epochOf(mapped[other]),
                    )
            }
            if (duplicate && !item.row.possibleDuplicate) {
                item.copy(row = item.row.copy(possibleDuplicate = true))
            } else {
                item
            }
        }
        // Own-transfer suggestion (refinement §9): opposite directions, same amount,
        // ±5min, both accounts resolved to *different* own accounts. Suggestion only.
        val transferIds = mutableSetOf<String>()
        for (i in flagged.indices) {
            for (j in i + 1 until flagged.size) {
                val a = flagged[i]
                val b = flagged[j]
                val aAmount = a.fields.amount
                val bAmount = b.fields.amount
                val aAccount = a.fields.suggestedAccountId
                val bAccount = b.fields.suggestedAccountId
                if (aAmount == null || bAmount == null || aAmount != bAmount) continue
                if (aAccount == null || bAccount == null || aAccount == bAccount) continue
                if (a.fields.direction == b.fields.direction) continue
                if (kotlin.math.abs(epochOf(a) - epochOf(b)) > 300_000L) continue
                transferIds += a.row.id
                transferIds += b.row.id
            }
        }
        if (transferIds.isEmpty()) {
            flagged
        } else {
            flagged.map { item ->
                if (item.row.id in transferIds) item.copy(possibleTransfer = true) else item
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

    /**
     * Stage one parsed capture. Duplicate hashes are ignored by the unique constraint.
     *
     * [knownHashes] / [knownRefs] let a batch caller (SMS backfill) preload the
     * dedup maps once via [preloadKnownCaptures] instead of refetching every
     * detected row per message; the maps are updated in place on insert/merge.
     * The returned [StageOutcome] tells the caller exactly what happened —
     * the backfill counters must never count a duplicate replay as "found".
     */
    suspend fun stage(
        sourceName: String,
        sender: String,
        body: String,
        timestampEpochMs: Long,
        parsed: ParsedCapture,
        thumbPath: String? = null,
        originalPath: String? = null,
        dateIso: String? = null,
        knownHashes: MutableSet<String>? = null,
        knownRefs: MutableMap<String, CapturedItemRow>? = null,
    ): Result<StageOutcome> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val hash = dedupHash(sender, body, timestampEpochMs)
        if (knownHashes != null && hash in knownHashes) {
            return@runCatching StageOutcome(StageKind.DUPLICATE_IGNORED)
        }
        // Refinement R2: exact UPI ref/RRN match across sources auto-merges into the
        // existing Detected item (richer fields win, sources union) instead of staging a duplicate.
        val senderClass = classifySender(sender, sourceName)
        val cappedPct = minOf(parsed.confidencePct, senderClass.confidenceCap)
        val cappedTier = com.ezfinance.app.data.capture.tierForPct(cappedPct)
        val mergedRef = parsed.ref
        if (mergedRef != null && senderClass.kind != com.ezfinance.app.data.capture.SenderKind.UNKNOWN) {
            val existingRow = if (knownRefs != null) {
                knownRefs[mergedRef]
            } else {
                runCatching { source.listDetected(userId) }.getOrDefault(emptyList())
                    .firstOrNull { fieldsFromJson(it.parsed).ref == mergedRef }
            }
            if (existingRow != null) {
                val existing = fieldsFromJson(existingRow.parsed)
                val merged = existing.copy(
                    amount = existing.amount ?: parsed.amount,
                    direction = existing.direction.takeIf { it.isNotBlank() } ?: parsed.direction,
                    merchant = existing.merchant ?: parsed.merchant,
                    accountLast4 = existing.accountLast4 ?: parsed.accountLast4,
                    currency = existing.currency,
                    ref = mergedRef,
                    categoryHint = existing.categoryHint ?: parsed.categoryHint,
                    balanceAfter = parsed.balanceAfter ?: existing.balanceAfter,
                    sources = (existing.sources + sourceName).distinct(),
                )
                val conf = if (com.ezfinance.app.data.capture.confidencePctForTier(existingRow.confidence) >= cappedPct) {
                    existingRow.confidence
                } else {
                    cappedTier
                }
                source.updateParsed(userId, existingRow.id, CapturedParsedUpdate(merged.toJson(), conf))
                knownHashes?.add(hash)
                knownRefs?.let { refs ->
                    refs[mergedRef] = existingRow.copy(parsed = merged.toJson(), confidence = conf)
                }
                return@runCatching StageOutcome(StageKind.MERGED_BY_REF)
            }
        }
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
                    balanceAfter = parsed.balanceAfter,
                    sources = listOf(sourceName),
                ).toJson(),
                confidence = cappedTier,
                status = "detected",
            ),
        )
        // Hash joins the known set so a replay later in this batch short-circuits
        // locally. The new row's ref is deliberately not added to knownRefs: the
        // server-generated id is unknown here, so a same-ref merge target must
        // come from the preload (pre-existing rows) — intra-run repeats of a brand
        // new ref insert separately, exactly as separate live captures did before.
        knownHashes?.add(hash)
        StageOutcome(StageKind.INSERTED)
    }

    /** What [stage] actually did — backfill counters depend on the distinction. */
    suspend fun preloadKnownCaptures(): Result<Pair<MutableSet<String>, MutableMap<String, CapturedItemRow>>> =
        runCatching {
            val rows = source.listDetected(userIdProvider())
            val hashes = rows.map { it.dedupHash }.toMutableSet()
            val refs = mutableMapOf<String, CapturedItemRow>()
            rows.forEach { row ->
                fieldsFromJson(row.parsed).ref?.let { ref -> refs.putIfAbsent(ref, row) }
            }
            hashes to refs
        }

    /**
     * Post a detected item through the ordinary transaction path (same validators
     * and FX snapshot rules as manual entry), then mark it added and purge the
     * raw body. Returns the created transaction id.
     */
    suspend fun add(item: CapturedItem, accountId: String, category: String?, direction: String, amount: Double, date: String): Result<String> = runCatching {
        RepoCache.invalidateAll()
        val description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment"
        // Refinement R1: resolve the category hint/name to a real category row
        // (kind follows direction); notes fallback only when unresolved.
        val isCredit = direction == "credit"
        val categories = runCatching { transactions.load().getOrThrow().categories }.getOrDefault(emptyList())
        val categoryName = category?.takeIf { it.isNotBlank() } ?: item.fields.categoryHint
        val resolvedCategoryId = categoryName?.let { name ->
            categories.firstOrNull {
                it.name.equals(name.trim(), ignoreCase = true) &&
                    it.kind == if (isCredit) "income" else "expense"
            }?.id ?: categories.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.id
        }
        val notes = buildList {
            if (resolvedCategoryId == null) {
                categoryName?.takeIf { it.isNotBlank() }?.let { add("AutoCapture category: $it") }
            }
            item.fields.ref?.let { add("Ref: $it") }
        }.joinToString(" · ").ifBlank { null }
        val created = transactions.create(
            TransactionInput(
                description = description,
                amount = amount,
                direction = if (isCredit) "in" else "out",
                date = date,
                accountId = accountId,
                categoryId = resolvedCategoryId,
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
        learnAccountLink(item, accountId)
        created.id
    }

    /**
     * Ledger-routed add (refinement R4): posts through the ledger entry path with
     * the capture currency, then marks added + purges raw body like [add].
     * Direction: credit (money in from contact) → "out" (You Got);
     * debit (money out to contact) → "in" (You Gave).
     */
    suspend fun addLedger(
        item: CapturedItem,
        contactId: String,
        direction: String,
        amount: Double,
        date: String,
    ): Result<String> = runCatching {
        RepoCache.invalidateAll()
        val created = ledger.create(
            LedgerInput(
                amount = amount,
                direction = if (direction == "credit") "out" else "in",
                contactId = contactId,
                date = date,
                description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                currency = item.fields.currency,
            ),
        ).getOrThrow()
        val userId = userIdProvider()
        source.updateStatus(
            userId,
            item.row.id,
            CapturedStatusUpdate(status = "added", linkedTransactionId = created.row.id, rawBody = null),
        )
        learnAccountLink(item, null)
        created.row.id
    }

    /** Persist a bank-key+last4 → account link so future captures resolve instantly. */
    suspend fun upsertAccountLink(bankKey: String?, last4: String?, accountId: String): Result<Unit> = runCatching {
        val key = accountLinkKey(bankKey, last4) ?: return@runCatching
        source.upsertRule(
            CaptureRuleRow(
                userId = userIdProvider(),
                merchantKeyword = key,
                category = null,
                accountId = accountId,
            ),
        )
    }

    private suspend fun learnAccountLink(item: CapturedItem, accountId: String?) {
        val last4 = item.fields.accountLast4 ?: return
        val bankKey = classifySender(item.row.sender, item.row.source).bankKey ?: return
        val resolvedAccountId = accountId ?: item.fields.suggestedAccountId ?: return
        val key = accountLinkKey(bankKey, last4) ?: return
        runCatching {
            source.upsertRule(
                CaptureRuleRow(
                    userId = userIdProvider(),
                    merchantKeyword = key,
                    category = null,
                    accountId = resolvedAccountId,
                ),
            )
        }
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
