package com.ezfinance.app.ui.feature.budget

import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun item(
    id: String,
    amount: Double = 100.0,
    spent: Double = 0.0,
    currency: String = "USD",
    active: Boolean = true,
    categoryId: String? = null,
) = BudgetItem(
    budget = BudgetRow(
        id = id,
        name = "Budget $id",
        amount = amount,
        currency = currency,
        categoryId = categoryId,
        isActive = active,
    ),
    spent = spent,
    remaining = amount - spent,
    percent = if (amount > 0) spent / amount * 100.0 else 0.0,
)

private fun form(name: String = "Groceries", amount: String = "100") = BudgetUiState(
    name = name,
    amount = amount,
    currency = "USD",
    period = "monthly",
)

class BudgetViewModelTest {

    @Test
    fun `form validation names the problem before any write`() {
        assertNull(validateBudgetForm(form()))
        assertTrue(validateBudgetForm(form(name = " "))!!.contains("Name"))
        assertTrue(validateBudgetForm(form(amount = "abc"))!!.contains("number"))
        assertTrue(validateBudgetForm(form(amount = "0"))!!.contains("greater"))
        assertTrue(validateBudgetForm(form().copy(period = "custom", startDate = "2026-11-01"))!!.contains("dates"))
        assertTrue(
            validateBudgetForm(
                form().copy(period = "custom", startDate = "2026-11-10", endDate = "2026-11-01"),
            )!!.contains("after"),
        )
    }

    @Test
    fun `form maps optional fields to a canonical input`() {
        val input = budgetInputFrom(
            form().copy(
                categoryId = " cat-1 ",
                parentId = " parent-1 ",
                notes = "  weekly shop  ",
                rolloverEnabled = true,
                recurring = true,
            ),
        )!!
        assertEquals("Groceries", input.name)
        assertEquals(100.0, input.amount, 1e-9)
        assertEquals("cat-1", input.categoryId)
        assertEquals("parent-1", input.parentId)
        assertEquals("weekly shop", input.notes)
        assertTrue(input.rollover)
        assertTrue(input.recurring)
        assertNull(budgetInputFrom(form(amount = "not-a-number")))
    }

    @Test
    fun `kpis never sum different currencies together`() {
        val snapshot = BudgetSnapshot(
            active = listOf(
                item("a", amount = 100.0, spent = 120.0),
                item("b", amount = 50.0, spent = 10.0),
                item("c", amount = 80.0, spent = 20.0, currency = "EUR"),
            ),
            history = emptyList(),
            groups = emptyList(),
            logs = emptyList(),
        )
        val kpis = budgetKpis(snapshot)
        assertEquals(150.0, kpis.budgeted["USD"]!!, 1e-9)
        assertEquals(130.0, kpis.spent["USD"]!!, 1e-9)
        assertEquals(20.0, kpis.remaining["USD"]!!, 1e-9)
        assertEquals(80.0, kpis.budgeted["EUR"]!!, 1e-9)
        assertEquals(1, kpis.overCount)
    }

    @Test
    fun `rollover preview is instant and clamped without writing`() {
        val target = item("a", amount = 100.0, spent = 40.0)
        val state = BudgetUiState(
            snapshot = BudgetSnapshot(listOf(target), emptyList(), emptyList(), emptyList()),
            drawer = BudgetDrawer.Rollover("a"),
            rolloverAmount = "20",
            today = "2026-11-28",
        )
        val preview = rolloverPreviewFrom(state, "a")!!
        assertEquals(80.0, preview.amount, 1e-9)
        assertEquals("2026-12-01", preview.range.start)
        assertNull(rolloverPreviewFrom(state.copy(rolloverAmount = "abc"), "a"))
    }

    @Test
    fun `tab selection exposes only that side of the snapshot`() {
        val snapshot = BudgetSnapshot(
            active = listOf(item("a")),
            history = listOf(item("b", active = false)),
            groups = emptyList(),
            logs = emptyList(),
        )
        assertEquals(listOf("a"), itemsForTab(snapshot, BudgetTab.ACTIVE.key).map { it.budget.id })
        assertEquals(listOf("b"), itemsForTab(snapshot, BudgetTab.HISTORY.key).map { it.budget.id })
        assertEquals(emptyList<BudgetItem>(), itemsForTab(null, BudgetTab.ACTIVE.key))
    }
}
