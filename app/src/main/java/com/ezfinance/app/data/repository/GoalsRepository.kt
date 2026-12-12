package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.EntryMetadataUpdate
import com.ezfinance.app.data.model.GoalAllocation
import com.ezfinance.app.data.model.GoalAppearance
import com.ezfinance.app.data.model.GoalCurrentUpdate
import com.ezfinance.app.data.model.GoalDeleteUpdate
import com.ezfinance.app.data.model.GoalEntryRow
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.model.GoalInsert
import com.ezfinance.app.data.model.GoalLogInsert
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GoalStatusUpdate
import com.ezfinance.app.data.model.GoalUpdate
import com.ezfinance.app.data.model.PriorityRow
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.Instant
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.max

enum class DerivedGoalStatus(val key: String) {
    UPCOMING("upcoming"),
    IN_PROGRESS("in_progress"),
    DELAYED("delayed"),
    COMPLETED("completed"),
    ARCHIVED("archived"),
}

data class GoalItem(
    val goal: GoalRow,
    val status: DerivedGoalStatus,
    val paused: Boolean,
    val appearance: GoalAppearance,
    val percent: Double,
)

data class GoalsSnapshot(
    val goals: List<GoalItem>,
    val logs: List<GoalLogRow>,
    val priorities: List<PriorityRow>,
)

/** Mirrors the web's ordered goalStatus thresholds; the `achieved` column is never written. */
fun goalStatus(goal: GoalRow, today: String): DerivedGoalStatus = when {
    goal.status == "archived" || goal.deletedAt != null -> DerivedGoalStatus.ARCHIVED
    goal.startDate != null && goal.startDate > today -> DerivedGoalStatus.UPCOMING
    goal.currentAmount >= goal.targetAmount -> DerivedGoalStatus.COMPLETED
    goal.endDate != null && goal.endDate < today -> DerivedGoalStatus.DELAYED
    else -> DerivedGoalStatus.IN_PROGRESS
}

/** Logs are ordered newest-first; the first (newest) matching event is authoritative. */
fun isPaused(goalId: String, logs: List<GoalLogRow>): Boolean {
    val event = logs.firstOrNull { it.goalId == goalId && (it.action == "paused" || it.action == "activated") }
    return event?.action == "paused"
}

fun appearanceOf(goalId: String, logs: List<GoalLogRow>): GoalAppearance {
    val metadata = logs.firstOrNull {
        it.goalId == goalId && (it.metadata["color"] != null || it.metadata["icon"] != null)
    }?.metadata ?: return GoalAppearance()
    val color = (metadata["color"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
    val icon = (metadata["icon"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
    return GoalAppearance(color, icon)
}

fun validateGoalInput(input: GoalInput): String? = when {
    input.name.isBlank() -> "Name is required"
    input.targetAmount <= 0.0 -> "Target must be greater than zero"
    input.currency.trim().length < 3 -> "Choose a currency"
    input.endDate.isNullOrBlank() -> "Choose a deadline"
    !input.startDate.isNullOrBlank() && input.endDate < input.startDate ->
        "Deadline must follow the start date"
    else -> null
}

fun validateContribution(amount: Double): String? =
    if (amount <= 0.0) "Amount must be greater than zero" else null

private fun roundCents(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

/** Web parity: the final leg absorbs the rounding remainder. */
fun allocationsFor(
    amount: Double,
    mode: String,
    goalId: String?,
    selectedIds: List<String>,
    goals: List<GoalRow>,
): List<GoalAllocation> {
    if (mode == "none" || amount <= 0.0) return emptyList()
    if (mode == "all") {
        return if (goalId != null && goals.any { it.id == goalId }) listOf(GoalAllocation(goalId, roundCents(amount))) else emptyList()
    }
    val usable = selectedIds.distinct().filter { id -> goals.any { it.id == id } }
    if (usable.isEmpty()) return emptyList()
    val share = roundCents(amount / usable.size)
    return usable.mapIndexed { index, id ->
        GoalAllocation(
            goalId = id,
            amount = if (index == usable.lastIndex) roundCents(amount - share * usable.lastIndex) else share,
        )
    }
}

fun allocationsMetadata(allocations: List<GoalAllocation>): JsonObject {
    if (allocations.isEmpty()) return JsonObject(emptyMap())
    val array = JsonArray(allocations.map { allocation ->
        JsonObject(
            mapOf(
                "goalId" to JsonPrimitive(allocation.goalId),
                "amount" to JsonPrimitive(allocation.amount),
            ),
        )
    })
    return JsonObject(mapOf("goalAllocations" to array))
}

/** Canonical read side: the exact key written by allocationsMetadata, never legacy flat keys. */
fun goalAllocationsFrom(entry: GoalEntryRow): List<GoalAllocation> {
    val array = entry.metadata["goalAllocations"] as? JsonArray ?: return emptyList()
    return array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = (obj["goalId"] as? JsonPrimitive)?.content ?: return@mapNotNull null
        val amount = (obj["amount"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        GoalAllocation(id, amount)
    }
}

fun unlinkAllocation(metadata: JsonObject, goalId: String): JsonObject {
    val remaining = goalAllocationsFrom(GoalEntryRow(id = "", metadata = metadata)).filter { it.goalId != goalId }
    return if (remaining.isEmpty()) JsonObject(metadata - "goalAllocations") else allocationsMetadata(remaining)
}

/** Cent-rounded, floored at zero; used for transaction-driven reversals. */
fun applyGoalChange(current: Double, signedDelta: Double): Double = max(0.0, roundCents(current + signedDelta))

fun buildGoalsSnapshot(
    goals: List<GoalRow>,
    logs: List<GoalLogRow>,
    priorities: List<PriorityRow>,
    today: String,
): GoalsSnapshot = GoalsSnapshot(
    goals = goals.filter { it.deletedAt == null }.map { goal ->
        GoalItem(
            goal = goal,
            status = goalStatus(goal, today),
            paused = isPaused(goal.id, logs),
            appearance = appearanceOf(goal.id, logs),
            percent = if (goal.targetAmount > 0) goal.currentAmount / goal.targetAmount * 100.0 else 0.0,
        )
    },
    logs = logs,
    priorities = priorities,
)

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface GoalsDataSource {
    suspend fun listGoals(userId: String): List<GoalRow>
    suspend fun listLogs(userId: String): List<GoalLogRow>
    suspend fun listPriorities(userId: String): List<PriorityRow>
    suspend fun listEntries(userId: String): List<GoalEntryRow>
    suspend fun insertGoal(row: GoalInsert): GoalRow
    suspend fun updateGoal(userId: String, id: String, row: GoalUpdate): GoalRow
    suspend fun updateCurrent(userId: String, id: String, row: GoalCurrentUpdate): GoalRow

    /**
     * Audit M6: compare-and-swap on current_amount so interleaved contributions
     * (UI + Munim) cannot lose an update. Default (fakes) delegates unconditionally;
     * the Supabase implementation filters on the expected value and returns null
     * when a concurrent write won the race.
     */
    suspend fun updateCurrentCas(userId: String, id: String, expectedCurrent: Double, row: GoalCurrentUpdate): GoalRow? =
        updateCurrent(userId, id, row)
    suspend fun updateStatus(userId: String, id: String, row: GoalStatusUpdate): GoalRow
    suspend fun softDelete(userId: String, id: String, row: GoalDeleteUpdate): GoalRow
    suspend fun insertLog(row: GoalLogInsert): GoalLogRow
    suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate): GoalEntryRow
}

class SupabaseGoalsDataSource : GoalsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listGoals(userId: String) = fetchAllPages { from, to -> postgrest["goals"].select {

        filter { eq("user_id", userId) }
        order("created_at", Order.DESCENDING)
            range(from, to)
        }.decodeList<GoalRow>() }

    override suspend fun listLogs(userId: String) = fetchAllPages { from, to -> postgrest["goal_logs"].select {

        filter { eq("user_id", userId) }
        order("created_at", Order.DESCENDING)
            range(from, to)
        }.decodeList<GoalLogRow>() }

    override suspend fun listPriorities(userId: String) = fetchAllPages { from, to -> postgrest["priorities"].select {

        filter { eq("user_id", userId) }
        order("rank", Order.ASCENDING)
            range(from, to)
        }.decodeList<PriorityRow>() }

    override suspend fun listEntries(userId: String) = fetchAllPages { from, to -> postgrest["ledger_entries"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<GoalEntryRow>() }

    override suspend fun insertGoal(row: GoalInsert) = postgrest["goals"]
        .insert(row) { select() }
        .decodeSingle<GoalRow>()

    override suspend fun updateGoal(userId: String, id: String, row: GoalUpdate) = postgrest["goals"]
        .update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<GoalRow>()

    override suspend fun updateCurrent(userId: String, id: String, row: GoalCurrentUpdate) = postgrest["goals"]
        .update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<GoalRow>()

    override suspend fun updateCurrentCas(userId: String, id: String, expectedCurrent: Double, row: GoalCurrentUpdate): GoalRow? =
        postgrest["goals"].update(row) {
            filter {
                eq("id", id)
                eq("user_id", userId)
                eq("current_amount", expectedCurrent)
            }
            select()
        }.decodeList<GoalRow>().firstOrNull()

    override suspend fun updateStatus(userId: String, id: String, row: GoalStatusUpdate) = postgrest["goals"]
        .update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<GoalRow>()

    override suspend fun softDelete(userId: String, id: String, row: GoalDeleteUpdate) = postgrest["goals"]
        .update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<GoalRow>()

    override suspend fun insertLog(row: GoalLogInsert) = postgrest["goal_logs"]
        .insert(row) { select() }
        .decodeSingle<GoalLogRow>()

    override suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate) =
        postgrest["ledger_entries"]
            .update(row) {
                filter { eq("id", id); eq("user_id", userId) }
                select()
            }.decodeSingle<GoalEntryRow>()
}

class GoalsRepository(
    private val source: GoalsDataSource = SupabaseGoalsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage goals")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val todayProvider: () -> String = { LocalDate.now().toString() },
) {

    suspend fun load(): Result<GoalsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "goals:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<GoalsSnapshot> = runCatching {
        val id = userIdProvider()
        buildGoalsSnapshot(source.listGoals(id), source.listLogs(id), source.listPriorities(id), todayProvider())
    }

    suspend fun create(input: GoalInput): Result<GoalItem> = runCatching {
        RepoCache.invalidateAll()
        validateGoalInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val status = sanitizeStatus(input.status)
        val created = source.insertGoal(
            GoalInsert(
                userId = userId,
                name = input.name.trim(),
                targetAmount = input.targetAmount,
                currency = input.currency.trim().uppercase(),
                status = status,
                startDate = input.startDate?.takeIf { it.isNotBlank() },
                endDate = input.endDate?.takeIf { it.isNotBlank() },
                priorityId = input.priorityId?.takeIf { it.isNotBlank() },
                notes = input.notes?.takeIf { it.isNotBlank() },
            ),
        )
        source.insertLog(
            GoalLogInsert(
                goalId = created.id,
                userId = userId,
                action = "created",
                amount = created.targetAmount,
                metadata = appearanceMetadata(input, name = created.name),
            ),
        )
        buildGoalItem(created, source.listLogs(userId), todayProvider())
    }

    suspend fun update(id: String, input: GoalInput): Result<GoalItem> = runCatching {
        RepoCache.invalidateAll()
        validateGoalInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val goal = source.listGoals(userId).firstOrNull { it.id == id && it.deletedAt == null }
            ?: error("Goal not found")
        val status = sanitizeStatus(input.status)
        val updated = source.updateGoal(
            userId,
            id,
            GoalUpdate(
                name = input.name.trim(),
                targetAmount = input.targetAmount,
                currency = input.currency.trim().uppercase(),
                status = status,
                startDate = input.startDate?.takeIf { it.isNotBlank() },
                endDate = input.endDate?.takeIf { it.isNotBlank() },
                priorityId = input.priorityId?.takeIf { it.isNotBlank() },
                notes = input.notes?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
            ),
        )
        val metadata = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
        metadata["fields"] = JsonArray(
            listOf("name", "target_amount", "currency", "status", "start_date", "end_date", "priority_id", "notes")
                .map { JsonPrimitive(it) },
        )
        input.color?.takeIf { it.isNotBlank() }?.let { metadata["color"] = JsonPrimitive(it) }
        input.icon?.takeIf { it.isNotBlank() }?.let { metadata["icon"] = JsonPrimitive(it) }
        source.insertLog(
            GoalLogInsert(goalId = id, userId = userId, action = "updated", amount = updated.targetAmount, metadata = JsonObject(metadata)),
        )
        buildGoalItem(updated, source.listLogs(userId), todayProvider())
    }

    /** Add/deduct changes current_amount directly (web parity: no extra rounding here). */
    suspend fun contribute(
        id: String,
        amount: Double,
        mode: String,
        transactionId: String? = null,
        date: String? = null,
    ): Result<GoalItem> = runCatching {
        RepoCache.invalidateAll()
        validateContribution(amount)?.let { error(it) }
        val userId = userIdProvider()
        // Audit M6: CAS loop — re-read and retry when a concurrent write lands first.
        var previous = 0.0
        var current = 0.0
        var updated: GoalRow? = null
        var attempt = 0
        while (updated == null) {
            val goal = source.listGoals(userId).firstOrNull { it.id == id && it.deletedAt == null }
                ?: error("Goal not found")
            previous = max(0.0, goal.currentAmount)
            val signedAttempt = if (mode == "deduct") -amount else amount
            current = max(0.0, previous + signedAttempt)
            updated = source.updateCurrentCas(userId, id, goal.currentAmount, GoalCurrentUpdate(current, nowProvider()))
            if (updated == null && ++attempt >= 3) error("Goal changed while saving — try again")
        }
        val signed = if (mode == "deduct") -amount else amount
        val metadata = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
        metadata["previous_amount"] = JsonPrimitive(previous)
        metadata["new_amount"] = JsonPrimitive(current)
        if (transactionId != null) metadata["transaction_id"] = JsonPrimitive(transactionId)
        if (date != null) metadata["date"] = JsonPrimitive(date)
        source.insertLog(
            GoalLogInsert(
                goalId = id,
                userId = userId,
                action = if (signed >= 0) "contribution" else "deduction",
                amount = kotlin.math.abs(signed),
                metadata = JsonObject(metadata),
            ),
        )
        buildGoalItem(updated, source.listLogs(userId), todayProvider())
    }

    /** Pause is log-only: the canonical goals table has no paused column. */
    suspend fun setPaused(id: String, paused: Boolean): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        source.insertLog(
            GoalLogInsert(
                goalId = id,
                userId = userId,
                action = if (paused) "paused" else "activated",
                metadata = JsonObject(mapOf("paused" to JsonPrimitive(paused))),
            ),
        )
    }

    suspend fun setStatus(id: String, status: String): Result<GoalItem> = runCatching {
        RepoCache.invalidateAll()
        val value = sanitizeStatus(status)
        val userId = userIdProvider()
        val updated = source.updateStatus(userId, id, GoalStatusUpdate(value, nowProvider()))
        source.insertLog(
            GoalLogInsert(
                goalId = id,
                userId = userId,
                action = if (value == "archived") "archived" else "unarchived",
                metadata = JsonObject(mapOf("status" to JsonPrimitive(value))),
            ),
        )
        buildGoalItem(updated, source.listLogs(userId), todayProvider())
    }

    suspend fun linkedEntries(goalId: String): Result<List<GoalEntryRow>> = runCatching {
        source.listEntries(userIdProvider()).filter { entry -> goalAllocationsFrom(entry).any { it.goalId == goalId } }
    }

    /**
     * Soft delete also unlinks canonical goalAllocations from affected ledger entries.
     * Audit H3: the goal is tombstoned FIRST, then entries unlink one by one — a
     * mid-loop failure can no longer leave a half-unlinked live goal (entries may
     * keep a stale allocation pointing at a deleted goal; true atomicity needs an RPC).
     */
    suspend fun softDelete(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val linked = source.listEntries(userId).filter { goalAllocationsFrom(it).any { allocation -> allocation.goalId == id } }
        source.softDelete(userId, id, GoalDeleteUpdate(nowProvider(), nowProvider()))
        for (entry in linked) {
            source.updateEntryMetadata(userId, entry.id, EntryMetadataUpdate(unlinkAllocation(entry.metadata, id)))
        }
        source.insertLog(
            GoalLogInsert(
                goalId = id,
                userId = userId,
                action = "deleted",
                metadata = JsonObject(mapOf("unlinked_entries" to JsonPrimitive(linked.size))),
            ),
        )
    }

    private fun sanitizeStatus(status: String): String = when (status) {
        "archived" -> "archived"
        else -> "active" // completion is derived; 'achieved' is never written
    }

    private fun appearanceMetadata(input: GoalInput, name: String): JsonObject {
        val map = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
        input.color?.takeIf { it.isNotBlank() }?.let { map["color"] = JsonPrimitive(it) }
        input.icon?.takeIf { it.isNotBlank() }?.let { map["icon"] = JsonPrimitive(it) }
        map["name"] = JsonPrimitive(name)
        return JsonObject(map)
    }

    private fun buildGoalItem(goal: GoalRow, logs: List<GoalLogRow>, today: String) = GoalItem(
        goal = goal,
        status = goalStatus(goal, today),
        paused = isPaused(goal.id, logs),
        appearance = appearanceOf(goal.id, logs),
        percent = if (goal.targetAmount > 0) goal.currentAmount / goal.targetAmount * 100.0 else 0.0,
    )
}
