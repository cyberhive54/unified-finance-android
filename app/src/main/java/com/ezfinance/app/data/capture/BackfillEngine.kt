package com.ezfinance.app.data.capture

import android.content.Context
import android.provider.Telephony
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.StageKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.CancellationException as JavaCancellationException

/**
 * SMS backfill loop behind [BackfillService]. One run = one frozen date range
 * scanned oldest→newest in (date, _id) order. Progress + the exact resume
 * cursor are persisted to [CapturePrefs] every [BATCH_SIZE] messages, so:
 *  - screen-off / leaving the app: the foreground service keeps this alive;
 *  - process kill / swipe-away: the next run resumes at the exact next SMS
 *    (≤ one batch is replayed, and the dedup maps make replays free);
 *  - Pause keeps the cursor; Cancel (service-side) clears the run.
 *
 * Counters are honest: a duplicate replay is counted as a duplicate, never as
 * "found" — [com.ezfinance.app.data.repository.CaptureRepository.stage]
 * reports the real outcome per message.
 */
class BackfillEngine(
    context: Context,
    private val capture: CaptureRepository = CaptureRepository(),
) {
    private val appContext = context.applicationContext
    private val prefs = CapturePrefs(appContext)

    /**
     * Run (or resume) the backfill to completion. [onProgress] fires after
     * every persisted batch so the service can refresh its notification.
     * CancellationException propagates (pause/cancel/destroy) with the last
     * persisted batch intact; whoever cancels owns the final status write.
     */
    suspend fun run(onProgress: suspend (BackfillRunState) -> Unit = {}): BackfillRunState {
        val snapshot = prefs.preferences.first()
        var state = if (snapshot.backfill.isResumable) {
            snapshot.backfill.copy(status = "running", updatedAtMs = System.currentTimeMillis())
        } else {
            freshRunState(snapshot)
        }
        prefs.saveBackfill(state)
        onProgress(state)

        // Preload dedup maps once: per-SMS listDetected fetches were the old
        // scan's main slowdown (thousands of redundant full-page queries).
        val (knownHashes, knownRefs) = capture.preloadKnownCaptures().getOrElse { e ->
            prefs.saveBackfill(state.copy(status = "failed", updatedAtMs = System.currentTimeMillis()))
            throw e
        }

        val (selection, args) = backfillSelection(state)
        var sinceSave = 0
        var consecutiveFailures = 0
        val abortedByFailures = withContext(Dispatchers.IO) {
            var aborted = false
            val cursor = appContext.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                selection,
                args,
                "${Telephony.Sms.DATE} ASC, ${Telephony.Sms._ID} ASC",
            ) ?: error("SMS inbox query returned no cursor (permission?)")
            cursor.use {
                while (it.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val smsId = it.getLong(0)
                    val sender = it.getString(1).orEmpty()
                    val body = it.getString(2).orEmpty()
                    val date = it.getLong(3)
                    state = state.copy(
                        scannedCount = state.scannedCount + 1,
                        cursorMs = date,
                        cursorSmsId = smsId,
                    )
                    if (classifySender(sender).kind == SenderKind.UNKNOWN) {
                        state = state.copy(skippedNonBankCount = state.skippedNonBankCount + 1)
                    } else {
                        state = state.copy(eligibleCount = state.eligibleCount + 1)
                        val parsed = ParserRegistry.parse(sender, body)
                        if (parsed == null) {
                            state = state.copy(
                                skippedNotPaymentCount = state.skippedNotPaymentCount + 1,
                            )
                        } else {
                            val outcome = stageWithRetry(
                                sender = sender,
                                body = body,
                                date = date,
                                parsed = parsed,
                                knownHashes = knownHashes,
                                knownRefs = knownRefs,
                            )
                            outcome.fold(
                                onSuccess = { stageOutcome ->
                                    consecutiveFailures = 0
                                    state = when (stageOutcome.kind) {
                                        StageKind.INSERTED -> state.copy(
                                            foundCount = state.foundCount + 1,
                                            lastMerchant = parsed.merchant ?: state.lastMerchant,
                                            lastCategory = parsed.categoryHint ?: state.lastCategory,
                                        )
                                        StageKind.MERGED_BY_REF -> state.copy(
                                            mergedCount = state.mergedCount + 1,
                                            lastMerchant = parsed.merchant ?: state.lastMerchant,
                                            lastCategory = parsed.categoryHint ?: state.lastCategory,
                                        )
                                        StageKind.DUPLICATE_IGNORED -> state.copy(
                                            duplicateCount = state.duplicateCount + 1,
                                        )
                                    }
                                },
                                onFailure = {
                                    consecutiveFailures++
                                    state = state.copy(failedCount = state.failedCount + 1)
                                },
                            )
                            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                                // Outage/auth failure: stop at the last good batch
                                // instead of burning the whole inbox as "failed".
                                aborted = true
                                break
                            }
                        }
                    }
                    if (++sinceSave >= BATCH_SIZE) {
                        sinceSave = 0
                        val stamped = state.copy(updatedAtMs = System.currentTimeMillis())
                        // Persist from IO, then report. saveBackfill is a DataStore
                        // edit; safe to call from here (not inside the cursor block
                        // on the main thread — we are on Dispatchers.IO).
                        kotlinx.coroutines.runBlocking { prefs.saveBackfill(stamped) }
                        state = stamped
                        kotlinx.coroutines.runBlocking { onProgress(stamped) }
                    }
                }
            }
            aborted
        }

        state = state.copy(updatedAtMs = System.currentTimeMillis())
        state = if (abortedByFailures) {
            state.copy(status = "interrupted")
        } else {
            prefs.setLastBackfillMs(state.rangeEndMs)
            state.copy(status = "done")
        }
        prefs.saveBackfill(state)
        onProgress(state)
        return state
    }

    /** Fresh run window: configured range, backing off 1 day from the watermark. */
    private suspend fun freshRunState(snapshot: CapturePreferences): BackfillRunState {
        val now = System.currentTimeMillis()
        val rangeStart = if (snapshot.backfillRangeDays > 0) {
            now - snapshot.backfillRangeDays.toLong() * 24 * 60 * 60 * 1000
        } else {
            0L
        }
        val start = maxOf(rangeStart, snapshot.lastBackfillMs - DAY_MS, 0L)
        val total = withContext(Dispatchers.IO) { countSms(start, now) }
        return BackfillRunState(
            status = "running",
            rangeStartMs = start,
            rangeEndMs = now,
            totalCount = total,
            updatedAtMs = now,
        )
    }

    private fun countSms(startMs: Long, endMs: Long): Int {
        var count = 0
        val cursor = appContext.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            "${Telephony.Sms.DATE} >= ? AND ${Telephony.Sms.DATE} < ?",
            arrayOf(startMs.toString(), endMs.toString()),
            null,
        ) ?: return 0
        cursor.use { while (it.moveToNext()) count++ }
        return count
    }

    private suspend fun stageWithRetry(
        sender: String,
        body: String,
        date: Long,
        parsed: ParsedCapture,
        knownHashes: MutableSet<String>,
        knownRefs: MutableMap<String, com.ezfinance.app.data.model.CapturedItemRow>,
    ): Result<com.ezfinance.app.data.repository.StageOutcome> {
        var lastFailure: Throwable? = null
        repeat(STAGE_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(600L * attempt)
            capture.stage(
                sourceName = "sms_backfill",
                sender = sender,
                body = body,
                timestampEpochMs = date,
                parsed = parsed,
                knownHashes = knownHashes,
                knownRefs = knownRefs,
            ).fold(
                onSuccess = { return Result.success(it) },
                onFailure = { lastFailure = it },
            )
        }
        return Result.failure(lastFailure ?: IllegalStateException("stage failed"))
    }

    companion object {
        const val BATCH_SIZE = 25
        const val MAX_CONSECUTIVE_FAILURES = 10
        const val STAGE_ATTEMPTS = 3
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}

/**
 * SQL selection for one run window + resume cursor. Pure (string literals for
 * the Telephony column names) so it is JVM-unit-testable without Android stubs.
 * Fresh: `date >= start AND date < end`. Resumed adds the exact cursor clause
 * `(date > cursor OR (date = cursor AND _id > cursorId))` — no chunk replays.
 */
fun backfillSelection(
    rangeStartMs: Long,
    rangeEndMs: Long,
    cursorMs: Long,
    cursorSmsId: Long,
): Pair<String, Array<String>> {
    val base = "date >= ? AND date < ?"
    val baseArgs = arrayOf(rangeStartMs.toString(), rangeEndMs.toString())
    if (cursorMs <= 0L) return base to baseArgs
    val selection = "($base) AND (date > ? OR (date = ? AND _id > ?))"
    return selection to (baseArgs + arrayOf(cursorMs.toString(), cursorMs.toString(), cursorSmsId.toString()))
}

fun backfillSelection(state: BackfillRunState): Pair<String, Array<String>> = backfillSelection(
    rangeStartMs = state.rangeStartMs,
    rangeEndMs = state.rangeEndMs,
    cursorMs = state.cursorMs,
    cursorSmsId = state.cursorSmsId,
)

/** True for cancellation (coroutine or Java type) — callers must not persist "failed" over it. */
fun Throwable.isCancellation(): Boolean =
    this is CancellationException || this is JavaCancellationException
