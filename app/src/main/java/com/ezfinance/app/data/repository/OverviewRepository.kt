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
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GoalLogRow
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

@Serializable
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

@Serializable
data class ProgressItem(
    val id: String,
    val name: String,
    val currency: String,
    val percent: Double,
    val detail: String,
    /** Budgets: spent in window. Goals: saved as of month end. */
    val spent: Double? = null,
    val total: Double? = null,
    val deadline: String? = null,
)

@Serializable
data class ActivityItem(val id: String, val summary: String, val kind: String, val createdAt: String)

@Serializable
data class GroupNetItem(val groupId: String, val name: String, val currency: String, val amount: Double)

/** Accounts carousel item. Null amount renders the "Active" state (no balance activity yet). */
@Serializable
data class OverviewAccountItem(
    val id: String,
    val name: String,
    val currency: String,
    val amount: Double?,
    val asOfDate: String?,
    val last4: String?,
)

@Serializable
data class RecentTxItem(
    val id: String,
    val description: String,
    val category: String?,
    val date: String,
    val amount: Double,
    val currency: String,
    val direction: String,
)

@Serializable
data class ContactBalanceItem(
    val id: String,
    val name: String,
    val balance: Double,
    val currency: String,
)

/** Bill dated within the next 7 days (bills carry a bill date, no due-date column yet). */
@Serializable
data class DueBillItem(
    val id: String,
    val name: String,
    val dueDate: String,
    val amount: Double?,
    val currency: String?,
)

@Serializable
data class OverviewSnapshot(
    val kpis: KpiSet,
    val budgets: List<ProgressItem>,
    val goals: List<ProgressItem>,
    val activity: List<ActivityItem>,
    val groupNets: List<GroupNetItem>,
    val accounts: List<OverviewAccountItem> = emptyList(),
    val contacts: List<ContactBalanceItem> = emptyList(),
    val recent: List<RecentTxItem> = emptyList(),
    val dueBills: List<DueBillItem> = emptyList(),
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
    suspend fun categories(userId: String): List<CategoryRow>
    suspend fun contacts(userId: String): List<ContactRow>
    suspend fun goalLogs(userId: String): List<GoalLogRow>
    suspend fun bills(userId: String): List<BillRow>
}

class SupabaseOverviewDataSource : OverviewDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun accounts(userId: String) = fetchAllPages { from, to -> postgrest["money_accounts"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<AccountRow>() }

    override suspend fun ledger(userId: String) = fetchAllPages { from, to -> postgrest["ledger_entries"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<TransactionRow>() }

    override suspend fun budgets(userId: String) = fetchAllPages { from, to -> postgrest["budgets"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<BudgetRow>() }

    override suspend fun goals(userId: String) = fetchAllPages { from, to -> postgrest["goals"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<GoalRow>() }

    // Group visibility is enforced by RLS (owner or member), not by a user_id filter.
    override suspend fun groups() = fetchAllPages { from, to -> postgrest["groups"].select {
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<GroupRow>() }

    override suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow> =
        if (groupIds.isEmpty()) emptyList() else fetchAllPages { from, to -> postgrest["split_expenses"].select {

            filter { isIn("group_id", groupIds.map { it as Any }) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<SplitExpenseRow>() }

    override suspend fun shares(groupIds: List<String>): List<SplitShareRow> =
        if (groupIds.isEmpty()) emptyList() else fetchAllPages { from, to -> postgrest["split_shares"].select {

            filter { isIn("group_id", groupIds.map { it as Any }) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<SplitShareRow>() }

    override suspend fun settlements(groupIds: List<String>): List<SettlementRow> =
        if (groupIds.isEmpty()) emptyList() else fetchAllPages { from, to -> postgrest["settlements"].select {

            filter { isIn("group_id", groupIds.map { it as Any }) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<SettlementRow>() }

    override suspend fun activity(userId: String) = fetchAllPages { from, to -> postgrest["activity"].select {
        filter { eq("user_id", userId) }
        order("created_at", Order.DESCENDING)
        range(from, to)
    }.decodeList<ActivityRow>() }

    override suspend fun categories(userId: String) = fetchAllPages { from, to -> postgrest["categories"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<CategoryRow>() }

    override suspend fun contacts(userId: String) = fetchAllPages { from, to -> postgrest["contacts"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<ContactRow>() }

    override suspend fun goalLogs(userId: String) = fetchAllPages { from, to -> postgrest["goal_logs"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<GoalLogRow>() }

    override suspend fun bills(userId: String) = fetchAllPages { from, to -> postgrest["ledger_bills"].select {

        filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<BillRow>() }
}

private fun MutableMap<String, Double>.add(currency: String, amount: Double) {
    this[currency] = (this[currency] ?: 0.0) + amount
}

/** Pure mapping: every number comes from the single balance engine, never a second formula.
 *  Month-aware (step 36): balances are as of [monthEnd], income/expenses are the
 *  selected month, budgets spend inside the month (intersected with any custom
 *  budget window), goals show saved-as-of from logs (fallback: current amount
 *  when no logs are supplied), groups/contacts as of month end. */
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
    monthStart: String = today.take(7) + "-01",
    monthEnd: String = today,
    categories: List<CategoryRow> = emptyList(),
    contacts: List<ContactRow> = emptyList(),
    goalLogs: List<GoalLogRow> = emptyList(),
    bills: List<BillRow> = emptyList(),
): OverviewSnapshot {
    val entries = ledger.map { it.toLedgerEntry() }
    val asOfEntries = entries.filter { it.date <= monthEnd }
    val livePersonal = entries.filter { it.source == "personal" && it.deletedAt == null && it.transferPairId == null }
    val balance = LinkedHashMap<String, Double>()
    for (account in accounts) {
        balance.add(account.currency, BalanceEngine.computeAccountBalance(asOfEntries.filter { it.currency == account.currency }, account.id, account.openingBalance))
    }
    val income = LinkedHashMap<String, Double>()
    val expenseTotals = LinkedHashMap<String, Double>()
    for (entry in livePersonal) {
        if (entry.date !in monthStart..monthEnd) continue
        if (entry.direction == "in") income.add(entry.currency, entry.amount)
        else expenseTotals.add(entry.currency, entry.amount)
    }

    val owed = LinkedHashMap<String, Double>()
    val owe = LinkedHashMap<String, Double>()
    val contactNames = contacts.associate { it.id to it.name }
    val contactItems = mutableListOf<ContactBalanceItem>()
    val ledgerRows = asOfEntries.filter { it.source == "ledger" && it.deletedAt == null }
    for (contactId in ledgerRows.mapNotNull { it.contactId }.distinct()) {
        // Audit H4: group by currency first — never net a contact across currencies.
        val byCurrency = ledgerRows.filter { it.contactId == contactId }.groupBy { it.currency }
        for ((currency, rows) in byCurrency) {
            val net = BalanceEngine.computeContactBalance(rows, contactId)
            if (net > 0) owed.add(currency, net) else if (net < 0) owe.add(currency, -net)
            if (kotlin.math.abs(net) >= 0.01) {
                contactItems += ContactBalanceItem(contactId, contactNames[contactId] ?: "Contact", net, currency)
            }
        }
    }

    val accountItems = accounts.filter { it.isActive }.map { account ->
        val accEntries = asOfEntries.filter { it.accountId == account.id }
        val amount = if (accEntries.isEmpty() && account.openingBalance == 0.0) null
            else BalanceEngine.computeAccountBalance(asOfEntries.filter { it.currency == account.currency }, account.id, account.openingBalance)
        OverviewAccountItem(
            id = account.id,
            name = account.name,
            currency = account.currency,
            amount = amount,
            asOfDate = accEntries.maxOfOrNull { it.date },
            last4 = Regex("\\d{4,}").find(account.notes.orEmpty())?.let { "XX" + it.value.takeLast(4) },
        )
    }

    val budgetProgress = budgets.filter { it.isActive && it.deletedAt == null }.map { budget ->
        val winStart = if (budget.period == "custom" && budget.startDate != null) maxOf(budget.startDate, monthStart) else monthStart
        val winEnd = if (budget.period == "custom" && budget.endDate != null) minOf(budget.endDate, monthEnd) else monthEnd
        // Audit C2: same formula as BudgetRepository — spend in USD via snapshots,
        // converted into the budget currency (never raw amounts vs budget.amount).
        val spendUsd = ledger.filter {
            it.source == "personal" && it.deletedAt == null && it.transferPairId == null &&
                it.direction == "out" && it.date in winStart..winEnd &&
                (budget.categoryId == null || it.categoryId == budget.categoryId)
        }.sumOf { it.amount * it.fxRateToUsd }
        val budgetRate = latestSnapshotRateToUsd(ledger, budget.currency)
        val spend = if (budgetRate != null && budgetRate > 0.0) spendUsd / budgetRate else spendUsd
        val percent = if (budget.amount > 0) spend / budget.amount * 100 else 0.0
        ProgressItem(
            budget.id, budget.name, budget.currency, percent,
            "${percent.toInt()}% used${if (percent > 100) " · over budget" else ""}",
            spent = spend, total = budget.amount,
        )
    }.sortedByDescending { it.percent }.take(2)

    fun savedAsOf(goal: GoalRow): Double {
        if (goalLogs.none { it.goalId == goal.id }) return goal.currentAmount
        val total = goalLogs.filter {
            it.goalId == goal.id &&
                (it.action == "contribution" || it.action == "deduct") &&
                it.createdAt.take(10) <= monthEnd
        }.fold(0.0) { sum, log -> sum + if (log.action == "deduct") -(log.amount ?: 0.0) else (log.amount ?: 0.0) }
        return total.coerceAtLeast(0.0)
    }
    val liveGoals = goals.filter { it.deletedAt == null && it.status != "archived" }
    val withDeadline = liveGoals.filter { !it.endDate.isNullOrBlank() }.sortedBy { it.endDate }
    val goalSelection = if (withDeadline.isNotEmpty()) listOf(withDeadline.first()) else liveGoals.take(3)
    val goalProgress = goalSelection.map { goal ->
        val saved = savedAsOf(goal)
        val percent = if (goal.targetAmount > 0) saved / goal.targetAmount * 100 else 0.0
        ProgressItem(
            goal.id, goal.name, goal.currency, percent, "${percent.toInt()}% · ${goal.status}",
            spent = saved, total = goal.targetAmount, deadline = goal.endDate,
        )
    }

    val expensesAsOf = expenses.filter { it.deletedAt == null && it.date <= monthEnd }
    val includedExpenseIds = expensesAsOf.map { it.id }.toSet()
    val groupNets = LinkedHashMap<Pair<String, String>, Double>()
    for (group in groups) {
        val groupExpenses = expensesAsOf.filter { it.groupId == group.id }
            .map { SplitExpense(it.id, it.payerUserId, it.amount, it.currency, it.splitRule, it.date, it.deletedAt) }
        val groupShares = shares.filter { it.groupId == group.id && it.splitExpenseId in includedExpenseIds }
            .map { SplitShare(it.id, it.splitExpenseId, it.userId, it.contactId, it.shareAmount, it.paidAmount, it.currency) }
        val groupSettlements = settlements.filter { it.groupId == group.id && it.date <= monthEnd }
            .map { Settlement(it.id, it.fromUserId, it.toUserId, it.amount, it.currency) }
        val currencies = groupExpenses.map { it.currency } + groupShares.map { it.currency } +
            groupSettlements.map { it.currency } + listOf(group.defaultCurrency)
        for (currency in currencies.distinct()) {
            val net = BalanceEngine.computeSplitNet(groupExpenses, groupShares, groupSettlements, userId, currency)
            val key = group.id to currency
            groupNets[key] = (groupNets[key] ?: 0.0) + net
        }
    }

    val categoryNames = categories.associate { it.id to it.name }
    val recent = ledger.filter {
        it.source == "personal" && it.deletedAt == null && it.transferPairId == null && it.date in monthStart..monthEnd
    }.sortedByDescending { it.date }.take(5)
        .map { row ->
            RecentTxItem(
                id = row.id, description = row.description,
                category = row.categoryId?.let { categoryNames[it] },
                date = row.date, amount = row.amount, currency = row.currency, direction = row.direction,
            )
        }

    val dueCutoff = runCatching { LocalDate.parse(today).plusDays(7).toString() }.getOrDefault(today)
    val dueBills = bills.filter { val d = it.billDate; d != null && d >= today && d <= dueCutoff }
        .sortedBy { it.billDate }
        .map { bill ->
            val linked = bill.ledgerEntryId?.let { lid -> entries.firstOrNull { it.id == lid } }
            DueBillItem(
                id = bill.id,
                name = bill.billNumber ?: "Bill",
                dueDate = bill.billDate.orEmpty(),
                amount = bill.billAmount ?: linked?.amount,
                // Currency always comes from the linked entry (bills have no currency column),
                // paired with whichever amount won above.
                currency = linked?.currency,
            )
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
        accounts = accountItems,
        contacts = contactItems,
        recent = recent,
        dueBills = dueBills,
    )
}

class OverviewRepository(
    private val source: OverviewDataSource = SupabaseOverviewDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to see your overview")
    },
    private val todayProvider: () -> String = { java.time.LocalDate.now().toString() },
) {
    suspend fun load(month: YearMonth? = null): Result<OverviewSnapshot> {
        val today = todayProvider()
        val resolved = month ?: YearMonth.from(LocalDate.parse(today))
        val start = resolved.atDay(1).toString()
        val end = if (resolved == YearMonth.from(LocalDate.parse(today))) today else resolved.atEndOfMonth().toString()
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "overview:$uid:$resolved") { loadUncached(start, end) }
    }

    private suspend fun loadUncached(monthStart: String, monthEnd: String): Result<OverviewSnapshot> = runCatching {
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
            monthStart = monthStart,
            monthEnd = monthEnd,
            categories = source.categories(userId),
            contacts = source.contacts(userId),
            goalLogs = source.goalLogs(userId),
            bills = source.bills(userId),
        )
    }
}
