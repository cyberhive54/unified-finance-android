package com.ezfinance.app.data.munim

import com.ezfinance.app.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

@Serializable
data class AiAuditInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("tool_name") val toolName: String,
    val args: JsonObject = JsonObject(emptyMap()),
    @SerialName("before_snapshot") val beforeSnapshot: JsonObject? = null,
    @SerialName("result_id") val resultId: String? = null,
    val actor: String = "auto",
    val status: String = "done",
    @SerialName("undo_note") val undoNote: String? = null,
)

/** Append-only Munim audit (0012_ai_audit.sql). Best-effort: if the table is not
 *  migrated yet the row is dropped silently and the tool result still returns. */
class MunimAuditRepository(
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to use Munim")
    },
) {
    /**
     * Audit M11: returns false (and logs) when the insert fails — e.g. the
     * ai_audit migration is absent — so callers can fail closed instead of
     * letting Munim write actions with no evidence trail.
     */
    suspend fun record(
        toolName: String,
        argsJson: String,
        before: String?,
        resultId: String?,
        actor: String,
        status: String,
        undoNote: String? = null,
    ): Boolean {
        return runCatching {
            val args = runCatching {
                kotlinx.serialization.json.Json.parseToJsonElement(argsJson) as? JsonObject
            }.getOrNull() ?: JsonObject(emptyMap())
            SupabaseProvider.client.postgrest["ai_audit"].insert(
                AiAuditInsert(
                    userId = userIdProvider(),
                    toolName = toolName,
                    args = args,
                    beforeSnapshot = before?.let {
                        buildJsonObject { put("text", JsonPrimitive(it.take(2000))) }
                    },
                    resultId = resultId,
                    actor = actor,
                    status = status,
                    undoNote = undoNote,
                ),
            )
            true
        }.onFailure { android.util.Log.w("MunimAudit", "audit insert failed", it) }
            .getOrDefault(false)
    }
}
