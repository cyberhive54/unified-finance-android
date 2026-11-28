package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.EntryMetadataUpdate
import com.ezfinance.app.data.model.GoalAllocation
import com.ezfinance.app.data.model.GoalEntryRow
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.model.GoalInsert
import com.ezfinance.app.data.model.GoalLogInsert
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GoalUpdate
import com.ezfinance.app.data.model.GoalCurrentUpdate
import com.ezfinance.app.data.model.GoalDeleteUpdate
import com.ezfinance.app.data.model.GoalStatusUpdate
import com.ezfinance.app.data.model.PriorityRow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"
private const val NOW = "2026-11-28T10:00:00Z"

private fun goal(
    id: String = "g1",
    target: Double = 100.0,
    current: Double = 0.0,
    status: String = "active",
    start: String? = null,
    end: String? = null,
    deletedAt: String? = null,
) = GoalRow(
    id = id,
    userId = "user-1",
    name = "Trip",
    targetAmount = target,
    currentAmount = current,
    status = status,
    startDate = start,
    endDate = end,
    deletedAt = deletedAt,
)

private fun log(
    action: String,
    amount: Double? = null,
    metadata: JsonObject = JsonObject(emptyMap()),
    createdAt: String = NOW,
) = GoalLogRow(
    id = "log-$action-$createdAt",
    goalId = "g1",
    userId = "user-1",
    action = action,
    amount = amount,
    metadata = metadata,
    createdAt = createdAt,
)

private fun entry(id: String, allocations: JsonObject) = GoalEntryRow(
    id = id,
    direction = "out",
    metadata = allocations,
)

private class FakeGoalsSource(
    private var goals: MutableList<GoalRow> = mutableListOf(),
    private val logs: MutableList<GoalLogRow> = mutableListOf(),
    private val entries: MutableList<GoalEntryRow> = mutableListOf(),
) : GoalsDataSource {
    override suspend fun listGoals(userId: String) = goals.toList()
    override suspend fun listLogs(userId: String) = logs.toList()
    override suspend fun listPriorities(userId: String) = emptyList<PriorityRow>()
    override suspend fun listEntries(userId: String) = entries.toList()

    override suspend fun insertGoal(row: GoalInsert): GoalRow {
        val created = goal(id = "new-goal", target = row.targetAmount, status = row.status, start = row.startDate, end = row.endDate)
        goals.add(created)
        return created
    }

    override suspend fun updateGoal(userId: String, id: String, row: GoalUpdate): GoalRow {
        val index = goals.indexOfFirst { it.id == id }.also { check(it >= 0) }
        goals[index] = goals[index].copy(
            name = row.name,
            targetAmount = row.targetAmount,
            currency = row.currency,
            status = row.status,
            startDate = row.startDate,
            endDate = row.endDate,
        )
        return goals[index]
    }

    override suspend fun updateCurrent(userId: String, id: String, row: GoalCurrentUpdate): GoalRow {
        val index = goals.indexOfFirst { it.id == id }.also { check(it >= 0) }
        goals[index] = goals[index].copy(currentAmount = row.currentAmount)
        return goals[index]
    }

    override suspend fun updateStatus(userId: String, id: String, row: GoalStatusUpdate): GoalRow {
        val index = goals.indexOfFirst { it.id == id }.also { check(it >= 0) }
        goals[index] = goals[index].copy(status = row.status)
        return goals[index]
    }

    override suspend fun softDelete(userId: String, id: String, row: GoalDeleteUpdate): GoalRow {
        val index = goals.indexOfFirst { it.id == id }.also { check(it >= 0) }
        goals[index] = goals[index].copy(deletedAt = row.deletedAt)
        return goals[index]
    }

    override suspend fun insertLog(row: GoalLogInsert): GoalLogRow {
        val saved = log(row.action, row.amount, row.metadata)
        logs.add(0, saved)
        return saved
    }

    override suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate): GoalEntryRow {
        val index = entries.indexOfFirst { it.id == id }.also { check(it >= 0) }
        entries[index] = entries[index].copy(metadata = row.metadata)
        return entries[index]
    }
}

class GoalsRepositoryTest {

    @Test
    fun `derived status follows the web order and never reads the achieved column`() {
        assertEquals(DerivedGoalStatus.UPCOMING, goalStatus(goal(current = 200.0, start = "2026-12-01"), TODAY))
        assertEquals(DerivedGoalStatus.COMPLETED, goalStatus(goal(current = 100.0), TODAY))
        assertEquals(DerivedGoalStatus.DELAYED, goalStatus(goal(current = 10.0, end = "2026-11-27"), TODAY))
        assertEquals(DerivedGoalStatus.IN_PROGRESS, goalStatus(goal(current = 10.0, end = TODAY), TODAY))
        assertEquals(DerivedGoalStatus.ARCHIVED, goalStatus(goal(status = "archived"), TODAY))
        assertEquals(DerivedGoalStatus.ARCHIVED, goalStatus(goal(deletedAt = NOW), TODAY))
        assertEquals(DerivedGoalStatus.IN_PROGRESS, goalStatus(goal(status = "achieved", current = 1.0), TODAY))
    }

    @Test
    fun `goal and contribution validation name the problem`() {
        val input = GoalInput("Trip", 100.0, "USD", startDate = "2026-11-01", endDate = "2026-12-01")
        assertNull(validateGoalInput(input))
        assertTrue(validateGoalInput(input.copy(name = " "))!!.contains("Name"))
        assertTrue(validateGoalInput(input.copy(targetAmount = 0.0))!!.contains("greater"))
        assertTrue(validateGoalInput(input.copy(currency = "US"))!!.contains("currency"))
        assertTrue(validateGoalInput(input.copy(endDate = null))!!.contains("deadline"))
        assertTrue(validateGoalInput(input.copy(endDate = "2026-10-31"))!!.contains("follow"))
        assertNull(validateContribution(1.0))
        assertTrue(validateContribution(0.0)!!.contains("greater"))
    }

    @Test
    fun `contribution clamps at zero and logs the signed change`() = runBlocking {
        val source = FakeGoalsSource(goals = mutableListOf(goal(current = 50.0)))
        val repo = GoalsRepository(source, { "user-1" }, { NOW }, { TODAY })
        repo.contribute("g1", 25.0, "add").getOrThrow()
        assertEquals(75.0, source.listGoals("user-1").first().currentAmount, 1e-9)
        assertEquals("contribution", source.listLogs("user-1").first().action)
        assertEquals(25.0, source.listLogs("user-1").first().amount!!, 1e-9)

        repo.contribute("g1", 100.0, "deduct").getOrThrow()
        assertEquals(0.0, source.listGoals("user-1").first().currentAmount, 1e-9)
        assertEquals("deduction", source.listLogs("user-1").first().action)
    }

    @Test
    fun `pause and appearance come from logs without writing a status`() = runBlocking {
        val appearance = JsonObject(mapOf("color" to JsonPrimitive("#51BD85"), "icon" to JsonPrimitive("target")))
        val logs = listOf(
            log("paused", metadata = appearance, createdAt = "2026-11-28T09:00:00Z"),
            log("activated", createdAt = "2026-11-28T08:00:00Z"),
        )
        assertTrue(isPaused("g1", logs))
        assertEquals("#51BD85", appearanceOf("g1", logs).color)
        assertEquals("target", appearanceOf("g1", logs).icon)
        assertFalse(isPaused("g1", logs.drop(1)))

        val source = FakeGoalsSource(goals = mutableListOf(goal()))
        val repo = GoalsRepository(source, { "user-1" }, { NOW }, { TODAY })
        repo.setPaused("g1", true).getOrThrow()
        assertEquals("active", source.listGoals("user-1").first().status)
        assertEquals("paused", source.listLogs("user-1").first().action)
    }

    @Test
    fun `allocations write and read the same goalAllocations key with remainder on the last leg`() {
        val goals = listOf(goal("a"), goal("b"), goal("c"))
        val allocations = allocationsFor(10.0, "selected", goalId = null, selectedIds = listOf("a", "b", "c"), goals = goals)
        assertEquals(listOf(3.33, 3.33, 3.34), allocations.map { it.amount })
        val entry = entry("e1", allocationsMetadata(allocations))
        assertEquals(allocations, goalAllocationsFrom(entry))
        assertEquals(
            listOf(GoalAllocation("g1", 4.0)),
            allocationsFor(4.0, "all", goalId = "g1", selectedIds = emptyList(), goals = goals + goal("g1")),
        )
        assertTrue(goalAllocationsFrom(entry("e2", JsonObject(emptyMap()))).isEmpty())
    }

    @Test
    fun `goal changes round to cents clamp at zero and reverse on delete`() {
        assertEquals(75.13, applyGoalChange(75.0, 0.126), 1e-9)
        assertEquals(0.0, applyGoalChange(5.0, -10.0), 1e-9)
        assertEquals(65.0, applyGoalChange(75.0, -10.0), 1e-9)
    }

    @Test
    fun `create never stores the achieved status and logs appearance`() = runBlocking {
        val source = FakeGoalsSource()
        val repo = GoalsRepository(source, { "user-1" }, { NOW }, { TODAY })
        repo.create(
            GoalInput("Trip", 100.0, "USD", endDate = "2026-12-31", status = "achieved", color = "#51BD85"),
        ).getOrThrow()
        assertEquals("active", source.listGoals("user-1").first().status)
        assertEquals("created", source.listLogs("user-1").first().action)
        assertEquals("#51BD85", (source.listLogs("user-1").first().metadata["color"] as? JsonPrimitive)?.content)
    }

    @Test
    fun `soft delete unlinks goalAllocations and logs the count`() = runBlocking {
        val allocations = allocationsMetadata(listOf(GoalAllocation("g1", 10.0), GoalAllocation("g2", 5.0)))
        val source = FakeGoalsSource(goals = mutableListOf(goal()), entries = mutableListOf(entry("e1", allocations)))
        val repo = GoalsRepository(source, { "user-1" }, { NOW }, { TODAY })
        repo.softDelete("g1").getOrThrow()
        assertEquals(listOf(GoalAllocation("g2", 5.0)), goalAllocationsFrom(source.listEntries("user-1").first()))
        assertEquals(1, (source.listLogs("user-1").first().metadata["unlinked_entries"] as? JsonPrimitive)?.content?.toInt())
    }

    @Test
    fun `snapshot derives status pause and appearance for each goal`() = runBlocking {
        val paused = JsonObject(mapOf("color" to JsonPrimitive("#51BD85")))
        val source = FakeGoalsSource(
            goals = mutableListOf(goal(current = 100.0)),
            logs = mutableListOf(log("paused", metadata = paused)),
        )
        val snapshot = GoalsRepository(source, { "user-1" }, { NOW }, { TODAY }).load().getOrThrow()
        assertEquals(DerivedGoalStatus.COMPLETED, snapshot.goals.first().status)
        assertTrue(snapshot.goals.first().paused)
        assertEquals("#51BD85", snapshot.goals.first().appearance.color)
    }
}
