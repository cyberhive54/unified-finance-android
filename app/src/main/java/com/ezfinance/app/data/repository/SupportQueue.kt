package com.ezfinance.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.supportQueueDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_support_queue")

/** One queued Help/Request submission (Phase 7). Screenshot bytes live in a file, not the row. */
@Serializable
data class SupportQueueEntry(
    val id: String,
    val userId: String,
    /** "help" | "request" — the unified service entry point. */
    val source: String,
    /** "question" (help) | "bug" | "feature" (request). */
    val type: String,
    val subject: String,
    val details: String,
    val appVersion: String,
    val deviceModel: String,
    val screenshotFile: String? = null,
    val screenshotMime: String? = null,
    val createdAt: String,
    val attempts: Int = 0,
    val lastError: String? = null,
)

const val SUPPORT_SCREENSHOT_MAX_BYTES = 3 * 1024 * 1024

fun validScreenshotMime(mime: String): Boolean =
    mime in setOf("image/jpeg", "image/png", "image/webp")

/** Form validation shared by Help contact and Request Centre. */
internal fun validateSupportForm(subject: String, details: String): String? = when {
    subject.isBlank() -> "Add a subject so the request is easy to find."
    subject.trim().length > 200 -> "Subject is too long (200 characters max)."
    details.isBlank() -> "Add a few details so we can help."
    details.trim().length > 5000 -> "Details are too long (5000 characters max)."
    else -> null
}

/**
 * Flush policy (pure, unit-tested): send in order, stop at the first failure so
 * ordering and attempt counts stay honest. Returns remaining entries + sent count.
 */
internal suspend fun flushSupportQueue(
    entries: List<SupportQueueEntry>,
    send: suspend (SupportQueueEntry) -> Result<Unit>,
): Pair<List<SupportQueueEntry>, Int> {
    var sent = 0
    var stopped = false
    val remaining = mutableListOf<SupportQueueEntry>()
    for (entry in entries) {
        if (stopped) {
            remaining += entry
            continue
        }
        send(entry).fold(
            onSuccess = { sent++ },
            onFailure = { error ->
                stopped = true
                remaining += entry.copy(
                    attempts = entry.attempts + 1,
                    lastError = error.message?.take(200) ?: "Send failed",
                )
            },
        )
    }
    return remaining to sent
}

/** On-device outbox for support submissions: JSON rows in DataStore, screenshots as files. */
class SupportQueueStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val outboxDir: File get() = File(context.filesDir, "support-outbox")

    val entries: Flow<List<SupportQueueEntry>> = context.supportQueueDataStore.data.map { prefs ->
        val raw = prefs[KEY] ?: return@map emptyList()
        runCatching { json.decodeFromString<List<SupportQueueEntry>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun enqueue(entry: SupportQueueEntry, screenshotBytes: ByteArray?): SupportQueueEntry =
        withContext(Dispatchers.IO) {
            val stored = if (screenshotBytes != null && entry.screenshotFile != null) {
                outboxDir.mkdirs()
                File(outboxDir, entry.screenshotFile).writeBytes(screenshotBytes)
                entry
            } else {
                entry.copy(screenshotFile = null, screenshotMime = null)
            }
            val current = entries.first()
            context.supportQueueDataStore.edit { it[KEY] = json.encodeToString(current + stored) }
            stored
        }

    suspend fun discard(id: String) {
        withContext(Dispatchers.IO) {
            val current = entries.first()
            current.firstOrNull { it.id == id }?.screenshotFile?.let { name ->
                runCatching { File(outboxDir, name).delete() }
            }
            context.supportQueueDataStore.edit {
                it[KEY] = json.encodeToString(current.filter { e -> e.id != id })
            }
        }
    }

    /** Persists the post-flush remainder and deletes screenshot files of sent entries. */
    internal suspend fun replaceAll(remaining: List<SupportQueueEntry>, sentIds: Set<String>) {
        withContext(Dispatchers.IO) {
            val before = entries.first()
            before.filter { it.id in sentIds }.forEach { entry ->
                entry.screenshotFile?.let { name ->
                    runCatching { File(outboxDir, name).delete() }
                }
            }
            context.supportQueueDataStore.edit { it[KEY] = json.encodeToString(remaining) }
        }
    }

    internal fun screenshotFile(name: String): File = File(outboxDir, name)

    private companion object {
        val KEY = stringPreferencesKey("entries_json")
    }
}

/** Sends queued entries through [SupportRepository], persisting whatever remains. */
class SupportOutboxSender(
    private val store: SupportQueueStore,
    private val repository: SupportRepository = SupportRepository(),
) {
    suspend fun flush(): Int {
        val entries = store.entries.first()
        if (entries.isEmpty()) return 0
        val (remaining, sent) = flushSupportQueue(entries) { entry ->
            val bytes = entry.screenshotFile?.let { name ->
                val file = store.screenshotFile(name)
                if (file.exists()) file.readBytes() else return@flushSupportQueue Result.failure(
                    IllegalStateException("Screenshot file is missing on this device"),
                )
            }
            repository.send(entry, bytes)
        }
        val sentIds = entries.map { it.id }.toSet() - remaining.map { it.id }.toSet()
        store.replaceAll(remaining, sentIds)
        return sent
    }
}
