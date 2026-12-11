package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import com.ezfinance.app.domain.BalanceEngine
import com.ezfinance.app.domain.Settlement
import com.ezfinance.app.domain.SplitExpense
import com.ezfinance.app.domain.SplitShare
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order

data class KpiSet(
    val balanceByCurrency: Map<String, Double> = emptyMap(),
    val incomeByCurrency: Map<String, Double> = emptyMap(),
    val expensesByCurrency: Map<String, Double> = emptyMap(),
    val owedByCurrency: Map<String, Double> = emptyMap(),
    val oweByCurrency: Map<String, Double> = emptyMap(),
) {
    val netByCurrency: Map<String, Double>
        get() = incomeByCurrency.keys.union(expensesByCurrency.keys).associateWith { currency ->
            (incomeByCurrency[currency] ?: 0.0) - (expensesByCurrency[currency] ?: 0.0)
        }
}

data class ProgressItem(
    val id: String,
    val name: String,
    val currency: String,
    val percent: Double,
    val detail: String,
)

data class ActivityItem(val id: String, val summary: String, val kind: String, val createdAt: String)

data class GroupNetItem(val groupId: String, val name: String, val currency: String, val amount: Double)

data class OverviewSnapshot(
    val kpis: KpiSet,
    val budgets: List<ProgressItem>,
    val goals: List<ProgressItem>,
    val activity: List<ActivityItem>,
    val groupNets: List<GroupNetItem>,
)

interface OverviewDataSource {
    suspend fun accounts(userId: String): List<AccountRow>
    suspend fun ledger(userId: String): List<TransactionRow>
    suspend fun budgets(userId: String): List<BudgetRow>
    suspend fun goals(userId: String): List<GoalRow>
    suspend fun groups(): List<GroupRow>
    suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow>
    suspend fun shares(groupIds: List<String>): List<SplitShareRow>
    suspend fun settlements(groupIds: List<String>): List<SettlementRow>
    suspend fun activity(userId: String): List<ActivityRow>
}

class SupabaseOverviewDataSource : OverviewDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun accounts(userId: String) = postgrest["money_accounts"].select {
        filter { eq("user_id", userId) }
    }.decodeList<AccountRow>()

    override suspend fun ledger(userId: String) = postgrest["ledger_entries"].select {
        filter { eq("user_id", userId) }
    }.decodeList<TransactionRow>()

    override suspend fun budgets(userId: String) = postgrest["budgets"].select {
        filter { eq("user_id", userId) }
    }.decodeList<BudgetRow>()

    override suspend fun goals(userId: String) = postgrest["goals"].select {
        filter { eq("user_id", userId) }
    }.decodeList<GoalRow>()

    // Group visibility is enforced by RLS (owner or member), not by a user_id filter.
    override suspend fun groups() = postgrest["groups"].select().decodeList<GroupRow>()

    override suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["split_expenses"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SplitExpenseRow>()

    override suspend fun shares(groupIds: List<String>): List<SplitShareRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["split_shares"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SplitShareRow>()

    override suspend fun settlements(groupIds: List<String>): List<SettlementRow> =
        if (groupIds.isEmpty()) emptyList() else postgrest["settlements"].select {
            filter { isIn("group_id", groupIds.map { it as Any }) }
        }.decodeList<SettlementRow>()

    override suspend fun activity(userId: String) = postgrest["activity"].select {
        filter { eq("user_id", userId) }
        order("created_at", Order.DESCENDING)
        limit(6)
    }.decodeList<ActivityRow>()
}

private fun MutableMap<String, Double>.add(currency: String, amount: Double) {
    this[currency] = (this[currency] ?: 0.0) + amount
}

private fun inPeriod(date: String, budget: BudgetRow, today: String): Boolean {
    val start = if (budget.period == "custom" && budget.startDate != null) budget.startDate else today.take(7) + "-01"
    val end = if (budget.period == "custom" && budget.endDate != null) budget.endDate else today.take(7) + "-31"
    return date in start..end
}

/** Pure mapping: every number comes from the single balance engine, never a second formula. */
fun buildOverview(
    accounts: List<AccountRow>,
    ledger: List<TransactionRow>,
    budgets: List<BudgetRow>,
    goals: List<GoalRow>,
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    shares: List<SplitShareRow>,
    settlements: List<SettlementRow>,
    activity: List<ActivityRow>,
    userId: String,
    today: String,
): OverviewSnapshot {
    val entries = ledger.map { it.toLedgerEntry() }
    val livePersonal = entries.filter { it.source == "personal" && it.deletedAt == null && it.transferPairId == null }
    val balance = LinkedHashMap<String, Double>()
    for (account in accounts) {
        balance.add(account.currency, BalanceEngine.computeAccountBalance(entries, account.id, account.openingBalance))
    }
    val income = LinkedHashMap<String, Double>()
    val expenseTotals = LinkedHashMap<String, Double>()
    val month = today.take(7)
    for (entry in livePersonal) {
        if (!entry.date.startsWith(month)) continue
        if (entry.direction == "in") income.add(entry.currency, entry.amount)
        else expenseTotals.add(entry.currency, entry.amount)
    }
    val owed = LinkedHashMap<String, Double>()
    val owe = LinkedHashMap<String, Double>()
    val ledgerRows = entries.filter { it.source == "ledger" && it.deletedAt == null }
    for (contactId in ledgerRows.mapNotNull { it.contactId }.distinct()) {
        val rows = ledgerRows.filter { it.contactId == contactId }
        val currency = rows.firstOrNull()?.currency ?: continue
        val net = BalanceEngine.computeContactBalance(rows, contactId)
        if (net > 0) owed.add(currency, net) else if (net < 0) owe.add(currency, -net)
    }

    val budgetProgress = budgets.filter { it.isActive && it.deletedAt == null }.take(3).map { budget ->
        val spend = livePersonal.filter {
            it.direction == "out" && inPeriod(it.date, budget, today) &&
                (budget.categoryId == null || it.categoryId == budget.categoryId)
        }.fold(0.0) { total, entry -> total + entry.amount }
        val percent = if (budget.amount > 0) spend / budget.amount * 100 else 0.0
        ProgressItem(
            budget.id, budget.name, budget.currency, percent,
            "${percent.toInt()}% used${if (percent > 100) " · over budget" else ""}",
        )
    }
    val goalProgress = goals.filter { it.deletedAt == null && it.status != "archived" }.take(3).map { goal ->
        val percent = if (goal.targetAmount > 0) goal.currentAmount / goal.targetAmount * 100 else 0.0
        ProgressItem(goal.id, goal.name, goal.currency, percent, "${percent.toInt()}% · ${goal.status}")
    }

    val groupNets = LinkedHashMap<Pair<String, String>, Double>()
    for (group in groups) {
        val groupExpenses = expenses.filter { it.groupId == group.id && it.deletedAt == null }
            .map { SplitExpense(it.id, it.payerUserId, it.amount, it.currency, it.splitRule, it.date, it.deletedAt) }
        val groupShares = shares.filter { it.groupId == group.id }
            .map { SplitShare(it.id, it.splitExpenseId, it.userId, it.contactId, it.shareAmount, it.paidAmount, it.currency) }
        val groupSettlements = settlements.filter { it.groupId == group.id }
            .map { Settlement(it.id, it.fromUserId, it.toUserId, it.amount, it.currency) }
        val currencies = groupExpenses.map { it.currency } + groupShares.map { it.currency } +
            groupSettlements.map { it.currency } + listOf(group.defaultCurrency)
        for (currency in currencies.distinct()) {
            val net = BalanceEngine.computeSplitNet(groupExpenses, groupShares, groupSettlements, userId, currency)
            val key = group.id to currency
            groupNets[key] = (groupNets[key] ?: 0.0) + net
        }
    }

    return OverviewSnapshot(
        kpis = KpiSet(balance, income, expenseTotals, owed, owe),
        budgets = budgetProgress,
        goals = goalProgress,
        activity = activity.sortedByDescending { it.createdAt }.take(6)
            .map { ActivityItem(it.id, it.summary, it.kind, it.createdAt) },
        groupNets = groupNets.filterValues { kotlin.math.abs(it) >= 0.01 }
            .map { (key, value) ->
                val group = groups.first { it.id == key.first }
                GroupNetItem(key.first, group.name, key.second, value)
            },
    )
}

class OverviewRepository(
    private val source: OverviewDataSource = SupabaseOverviewDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to see your overview")
    },
    private val todayProvider: () -> String = { java.time.LocalDate.now().toString() },
) {
    suspend fun load(): Result<OverviewSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "overview:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<OverviewSnapshot> = runCatching {
        val userId = userIdProvider()
        val groups = source.groups()
        val groupIds = groups.map { it.id }
        buildOverview(
            accounts = source.accounts(userId),
            ledger = source.ledger(userId),
            budgets = source.budgets(userId),
            goals = source.goals(userId),
            groups = groups,
            expenses = source.expenses(groupIds),
            shares = source.shares(groupIds),
            settlements = source.settlements(groupIds),
            activity = source.activity(userId),
            userId = userId,
            today = todayProvider(),
        )
    }
}
