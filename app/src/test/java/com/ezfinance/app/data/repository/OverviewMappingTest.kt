package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.TransactionRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun account(id: String, currency: String, opening: Double) = AccountRow(
    id = id, userId = "me", name = id, type = "checking", currency = currency, openingBalance = opening,
)

private fun entry(
    id: String,
    amount: Double,
    direction: String,
    source: String = "personal",
    accountId: String? = "a1",
    contactId: String? = null,
    categoryId: String? = null,
    transferPairId: String? = null,
    date: String = "2026-01-10",
) = TransactionRow(
    id = id, userId = "me", amount = amount, direction = direction, source = source,
    accountId = accountId, categoryId = categoryId, contactId = contactId,
    transferPairId = transferPairId, currency = "USD", date = date, description = id,
)

class OverviewMappingTest {

    private val snapshot = buildOverview(
        accounts = listOf(account("a1", "USD", 100.0), account("a2", "EUR", 50.0)),
        ledger = listOf(
            entry("salary", 1000.0, "in"),
            entry("rent", 300.0, "out", categoryId = "c1"),
            entry("transfer", 200.0, "out", transferPairId = "pair-1"),
            entry("gave", 200.0, "in", source = "ledger", contactId = "contact-1"),
            entry("got", 50.0, "out", source = "ledger", contactId = "contact-1"),
        ),
        budgets = listOf(
            BudgetRow("b1", "Food", 300.0, period = "monthly", categoryId = "c1"),
            BudgetRow("b2", "Inactive", 100.0, isActive = false),
        ),
        goals = listOf(GoalRow("g1", "Trip", 200.0, 50.0), GoalRow("g2", "Archived", 100.0, 10.0, status = "archived")),
        groups = listOf(GroupRow("group-1", "Trip", "USD")),
        expenses = listOf(
            SplitExpenseRow("e1", "group-1", payerUserId = "me", title = "Dinner", amount = 100.0, currency = "USD", date = "2026-01-05"),
        ),
        shares = listOf(
            SplitShareRow("s1", "e1", "group-1", userId = "me", shareAmount = 60.0, paidAmount = 100.0, currency = "USD"),
            SplitShareRow("s2", "e1", "group-1", userId = "bob", shareAmount = 40.0, currency = "USD"),
        ),
        settlements = listOf(SettlementRow("set-1", "group-1", "bob", "me", 10.0, "USD")),
        activity = listOf(
            ActivityRow("act-1", "added", "Older", "2026-01-01T10:00:00Z"),
            ActivityRow("act-2", "added", "Newer", "2026-01-02T10:00:00Z"),
        ),
        userId = "me",
        today = "2026-01-20",
    )

    @Test
    fun `balances and monthly totals use the single engine and exclude transfers`() {
        assertEquals(750.0, snapshot.kpis.balanceByCurrency.getValue("USD"), 1e-9)
        assertEquals(50.0, snapshot.kpis.balanceByCurrency.getValue("EUR"), 1e-9)
        assertEquals(1000.0, snapshot.kpis.incomeByCurrency.getValue("USD"), 1e-9)
        assertEquals(300.0, snapshot.kpis.expensesByCurrency.getValue("USD"), 1e-9)
        assertEquals(700.0, snapshot.kpis.netByCurrency.getValue("USD"), 1e-9)
    }

    @Test
    fun `contact ledger produces owed and owe amounts`() {
        assertEquals(150.0, snapshot.kpis.owedByCurrency.getValue("USD"), 1e-9)
        assertEquals(0.0, snapshot.kpis.oweByCurrency["USD"] ?: 0.0, 1e-9)
    }

    @Test
    fun `budget and goal progress exclude inactive and archived rows`() {
        assertEquals(1, snapshot.budgets.size)
        assertEquals("Food", snapshot.budgets.first().name)
        assertEquals(100.0, snapshot.budgets.first().percent, 1e-9)
        assertEquals(1, snapshot.goals.size)
        assertEquals(25.0, snapshot.goals.first().percent, 1e-9)
    }

    @Test
    fun `group net uses the signed in member and the engine`() {
        assertEquals(1, snapshot.groupNets.size)
        assertEquals(30.0, snapshot.groupNets.first().amount, 1e-9)
        assertEquals("Trip", snapshot.groupNets.first().name)
    }

    @Test
    fun `activity is newest first`() {
        assertEquals(2, snapshot.activity.size)
        assertEquals("Newer", snapshot.activity.first().summary)
        assertTrue(snapshot.activity.first().createdAt > snapshot.activity[1].createdAt)
    }

    private fun monthSnapshot(
        ledger: List<TransactionRow>,
        today: String,
        monthEnd: String,
        goals: List<GoalRow> = emptyList(),
        goalLogs: List<GoalLogRow> = emptyList(),
        bills: List<BillRow> = emptyList(),
        extraAccounts: List<AccountRow> = emptyList(),
    ) = buildOverview(
        accounts = listOf(account("a1", "USD", 0.0)) + extraAccounts,
        ledger = ledger,
        budgets = emptyList(),
        goals = goals,
        groups = emptyList(),
        expenses = emptyList(),
        shares = emptyList(),
        settlements = emptyList(),
        activity = emptyList(),
        userId = "me",
        today = today,
        monthStart = monthEnd.take(7) + "-01",
        monthEnd = monthEnd,
        goalLogs = goalLogs,
        bills = bills,
    )

    @Test
    fun `month end balances and income exclude later months`() {
        val jan = monthSnapshot(
            ledger = listOf(
                entry("jan-salary", 1000.0, "in", date = "2026-01-10"),
                entry("feb-salary", 2000.0, "in", date = "2026-02-10"),
            ),
            today = "2026-02-15",
            monthEnd = "2026-01-31",
        )
        assertEquals(1000.0, jan.kpis.balanceByCurrency.getValue("USD"), 1e-9)
        assertEquals(1000.0, jan.kpis.incomeByCurrency.getValue("USD"), 1e-9)
        assertEquals(1, jan.recent.size)
        assertEquals("jan-salary", jan.recent.first().id)
    }

    @Test
    fun `account with no activity and no opening balance shows no amount`() {
        val snap = monthSnapshot(
            ledger = emptyList(),
            today = "2026-01-20",
            monthEnd = "2026-01-31",
            extraAccounts = listOf(account("a2", "USD", 250.0)),
        )
        val byId = snap.accounts.associateBy { it.id }
        assertEquals(null, byId.getValue("a1").amount)
        assertEquals(250.0, byId.getValue("a2").amount!!, 1e-9)
    }

    @Test
    fun `due bills are only those dated within the next seven days`() {
        val snap = monthSnapshot(
            ledger = emptyList(),
            today = "2026-01-20",
            monthEnd = "2026-01-31",
            bills = listOf(
                BillRow(id = "soon", billDate = "2026-01-23", billAmount = 40.0, imageUrl = "https://x/1"),
                BillRow(id = "later", billDate = "2026-02-15", billAmount = 90.0, imageUrl = "https://x/2"),
                BillRow(id = "past", billDate = "2026-01-05", billAmount = 10.0, imageUrl = "https://x/3"),
            ),
        )
        assertEquals(listOf("soon"), snap.dueBills.map { it.id })
    }

    @Test
    fun `goals pick nearest deadline and saved amount as of month end`() {
        val snap = monthSnapshot(
            ledger = emptyList(),
            today = "2026-01-20",
            monthEnd = "2026-01-31",
            goals = listOf(
                GoalRow("g-late", "Later", 1000.0, 900.0, endDate = "2026-06-01"),
                GoalRow("g-soon", "Soon", 1000.0, 900.0, endDate = "2026-02-15"),
            ),
            goalLogs = listOf(
                GoalLogRow(id = "l1", goalId = "g-soon", userId = "me", action = "contribution", amount = 120.0, createdAt = "2026-01-10T00:00:00Z"),
                GoalLogRow(id = "l2", goalId = "g-soon", userId = "me", action = "deduct", amount = 20.0, createdAt = "2026-01-12T00:00:00Z"),
                GoalLogRow(id = "l3", goalId = "g-soon", userId = "me", action = "contribution", amount = 500.0, createdAt = "2026-02-05T00:00:00Z"),
            ),
        )
        assertEquals(1, snap.goals.size)
        assertEquals("g-soon", snap.goals.first().id)
        assertEquals(100.0, snap.goals.first().spent!!, 1e-9)
        assertEquals(10.0, snap.goals.first().percent, 1e-9)
    }
}
