package com.ezfinance.app.ui.feature.goals

import com.ezfinance.app.data.model.GoalAppearance
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.repository.DerivedGoalStatus
import com.ezfinance.app.data.repository.GoalItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"

private fun goal(
    id: String = "g1",
    target: Double = 100.0,
    current: Double = 0.0,
    status: String = "active",
    start: String? = null,
    end: String? = null,
    priority: String? = null,
    created: String = "2026-11-01T00:00:00Z",
    currency: String = "USD",
    deletedAt: String? = null,
) = GoalRow(
    id = id,
    userId = "user-1",
    name = "Goal $id",
    targetAmount = target,
    currentAmount = current,
    currency = currency,
    status = status,
    startDate = start,
    endDate = end,
    priorityId = priority,
    createdAt = created,
    deletedAt = deletedAt,
)

private fun item(
    id: String = "g1",
    target: Double = 100.0,
    current: Double = 0.0,
    status: String = "active",
    start: String? = null,
    end: String? = null,
    currency: String = "USD",
    deletedAt: String? = null,
) = GoalItem(
    goal = goal(id, target, current, status, start, end, currency = currency, deletedAt = deletedAt),
    status = when {
        status == "archived" || deletedAt != null -> DerivedGoalStatus.ARCHIVED
        start != null && start > TODAY -> DerivedGoalStatus.UPCOMING
        current >= target -> DerivedGoalStatus.COMPLETED
        end != null && end < TODAY -> DerivedGoalStatus.DELAYED
        else -> DerivedGoalStatus.IN_PROGRESS
    },
    paused = false,
    appearance = GoalAppearance(),
    percent = if (target > 0) current / target * 100.0 else 0.0,
)

class GoalsViewModelTest {

    @Test
    fun `deadline and priority sorts push missing values to the end`() {
        val goals = listOf(
            goal("a", end = null, priority = null),
            goal("b", end = "2026-12-10", priority = "p2"),
            goal("c", end = "2026-11-30", priority = "p1"),
        )
        val priorities = listOf(PriorityRow("p1", "user-1", "High", 1), PriorityRow("p2", "user-1", "Low", 5))
        assertEquals(listOf("c", "b", "a"), sortGoals(goals, "deadline", priorities).map { it.id })
        assertEquals(listOf("c", "b", "a"), sortGoals(goals, "priority", priorities).map { it.id })
    }

    @Test
    fun `progress amount and remaining sorts cover both directions`() {
        val goals = listOf(
            goal("a", target = 100.0, current = 10.0),
            goal("b", target = 200.0, current = 100.0),
            goal("c", target = 50.0, current = 40.0),
        )
        assertEquals(listOf("a", "b", "c"), sortGoals(goals, "progress-asc", emptyList()).map { it.id })
        assertEquals(listOf("c", "b", "a"), sortGoals(goals, "progress-desc", emptyList()).map { it.id })
        assertEquals(listOf("b", "a", "c"), sortGoals(goals, "amount-desc", emptyList()).map { it.id })
        assertEquals(listOf("c", "a", "b"), sortGoals(goals, "amount-asc", emptyList()).map { it.id })
        assertEquals(listOf("b", "a", "c"), sortGoals(goals, "remaining-desc", emptyList()).map { it.id })
        assertEquals(listOf("c", "a", "b"), sortGoals(goals, "remaining-asc", emptyList()).map { it.id })
        assertEquals(listOf("a", "b", "c"), sortGoals(goals, "created", emptyList()).map { it.id })
    }

    @Test
    fun `day status follows the web wording and ordering`() {
        assertEquals("Archived", daysStatus(goal(status = "archived"), TODAY))
        assertEquals("Goal completed", daysStatus(goal(current = 100.0), TODAY))
        assertEquals("Starts in 3 days", daysStatus(goal(start = "2026-12-01"), TODAY))
        assertEquals("No deadline set", daysStatus(goal(), TODAY))
        assertEquals("Due today", daysStatus(goal(end = TODAY), TODAY))
        assertEquals("2 days remaining", daysStatus(goal(end = "2026-11-30"), TODAY))
        assertEquals("1 day overdue", daysStatus(goal(end = "2026-11-27"), TODAY))
    }

    @Test
    fun `form validation names the problem before any write`() {
        assertNull(validateGoalForm(GoalsUiState(name = "Trip", target = "100", currency = "USD", endDate = "2026-12-31")))
        assertTrue(validateGoalForm(GoalsUiState(name = " ", target = "100", currency = "USD", endDate = "2026-12-31"))!!.contains("Name"))
        assertTrue(validateGoalForm(GoalsUiState(name = "Trip", target = "abc", currency = "USD", endDate = "2026-12-31"))!!.contains("number"))
        assertTrue(validateGoalForm(GoalsUiState(name = "Trip", target = "0", currency = "USD", endDate = "2026-12-31"))!!.contains("greater"))
        assertTrue(validateGoalForm(GoalsUiState(name = "Trip", target = "100", currency = "USD", endDate = ""))!!.contains("deadline"))
        assertNull(validateContributionForm("25", "add"))
        assertTrue(validateContributionForm("0", "add")!!.contains("greater"))
        assertTrue(validateContributionForm("10", "other")!!.contains("mode"))
    }

    @Test
    fun `sections and kpis keep currencies separate`() {
        val items = listOf(
            item("a", current = 100.0),
            item("b", status = "archived"),
            item("c", end = "2026-11-27"),
            item("d", currency = "EUR"),
        )
        val sections = goalSections(items)
        assertEquals(listOf("a", "c", "d"), sections[GoalSection.ACTIVE]?.map { it.goal.id })
        assertEquals(emptyList<String>(), sections[GoalSection.COMPLETED]?.map { it.goal.id })
        assertEquals(listOf("b"), sections[GoalSection.ARCHIVED]?.map { it.goal.id })

        val kpis = goalKpis(items)
        assertEquals(100.0, kpis.target["USD"]!!, 1e-9)
        assertEquals(100.0, kpis.target["EUR"]!!, 1e-9)
        assertEquals(3, kpis.activeCount)
    }
}
