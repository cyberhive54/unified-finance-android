package com.ezfinance.app.data.capture

import android.content.Context
import org.json.JSONObject
import java.io.File

data class QueuedCapture(
    val source: String,
    val sender: String,
    val body: String,
    val timestampEpochMs: Long,
)

/**
 * Append-only on-device queue between capture sources (SMS receiver,
 * notification listener) and the Inbox sync. Receivers cannot rely on the
 * Supabase session being warm, so they enqueue here; the Inbox drains the
 * queue into `captured_items` on load. One JSON object per line.
 */
object CaptureQueue {
    private fun file(context: Context): File = File(context.filesDir, "capture_queue.jsonl")

    @Synchronized
    fun enqueue(context: Context, item: QueuedCapture) {
        val line = JSONObject()
            .put("source", item.source)
            .put("sender", item.sender)
            .put("body", item.body)
            .put("ts", item.timestampEpochMs)
            .toString()
        file(context).appendText(line + "\n")
    }

    @Synchronized
    fun drain(context: Context): List<QueuedCapture> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        val items = f.readLines().mapNotNull { line ->
            runCatching {
                val json = JSONObject(line)
                QueuedCapture(
                    source = json.optString("source", "sms_live"),
                    sender = json.optString("sender"),
                    body = json.optString("body"),
                    timestampEpochMs = json.optLong("ts", 0L),
                ).takeIf { it.body.isNotBlank() }
            }.getOrNull()
        }
        f.delete()
        return items
    }
}
