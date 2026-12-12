package com.ezfinance.app.data.repository
import io.github.jan.supabase.postgrest.query.Order

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.domain.BalanceEngine
import com.ezfinance.app.domain.BalanceInput
import com.ezfinance.app.domain.Settlement
import com.ezfinance.app.domain.SimplifiedDebt
import com.ezfinance.app.domain.SplitExpense
import com.ezfinance.app.domain.SplitShare
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest

data class MemberNet(val memberId: String, val currency: String, val amount: Double)

data class GroupSummary(
    val id: String,
    val name: String,
    val currency: String,
    val myNetByCurrency: Map<String, Double>,
    val memberNets: List<MemberNet>,
    val suggestions: List<SimplifiedDebt>,
    val inviteCode: String?,
    /** Raw rows for the group-detail tabs; appended with defaults so positional constructors keep working. */
    val expenses: List<SplitExpenseRow> = emptyList(),
    val settlements: List<SettlementRow> = emptyList(),
)

interface GroupsDataSource {
    suspend fun groups(): List<GroupRow>
    suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow>
    suspend fun shares(groupIds: List<String>): List<SplitShareRow>
    suspend fun settlements(groupIds: List<String>): List<SettlementRow>
}

class SupabaseGroupsDataSource : GroupsDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    // RLS allows owners and members; a user_id filter would wrongly hide member groups.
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
}

/** Pure projection; all net arithmetic delegates to the golden-vector balance engine. */
fun buildGroupSummaries(
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    shares: List<SplitShareRow>,
    settlements: List<SettlementRow>,
    userId: String,
): List<GroupSummary> = groups.filter { it.deletedAt == null }.map { group ->
    val groupExpenses = expenses.filter { it.groupId == group.id && it.deletedAt == null }.map {
        SplitExpense(it.id, it.payerUserId, it.amount, it.currency, it.splitRule, it.date, it.deletedAt)
    }
    val groupShares = shares.filter { it.groupId == group.id }.map {
        SplitShare(it.id, it.splitExpenseId, it.userId, it.contactId, it.shareAmount, it.paidAmount, it.currency)
    }
    val groupSettlements = settlements.filter { it.groupId == group.id }.map {
        Settlement(it.id, it.fromUserId, it.toUserId, it.amount, it.currency)
    }
    val members = (group.memberUserIds + listOf(group.userId) +
        groupShares.mapNotNull { it.userId ?: it.contactId } +
        groupSettlements.flatMap { listOf(it.fromUserId, it.toUserId) }).distinct()
    val currencies = (groupExpenses.map { it.currency } + groupShares.map { it.currency } +
        groupSettlements.map { it.currency } + listOf(group.defaultCurrency)).distinct()

    val nets = mutableListOf<MemberNet>()
    for (currency in currencies) {
        for (member in members) {
            val amount = BalanceEngine.computeSplitNet(groupExpenses, groupShares, groupSettlements, member, currency)
            nets += MemberNet(member, currency, amount)
        }
    }
    val suggestions = currencies.flatMap { currency ->
        BalanceEngine.simplifyDebts(
            nets.filter { it.currency == currency }
                .filter { kotlin.math.abs(it.amount) >= 0.01 }
                .map { BalanceInput.Net(it.memberId, it.amount, currency) },
        )
    }

    GroupSummary(
        id = group.id,
        name = group.name,
        currency = group.defaultCurrency,
        myNetByCurrency = nets.filter { it.memberId == userId && kotlin.math.abs(it.amount) >= 0.01 }
            .associate { it.currency to it.amount },
        memberNets = nets.filter { kotlin.math.abs(it.amount) >= 0.01 },
        suggestions = suggestions,
        inviteCode = group.inviteCode,
        expenses = expenses.filter { it.groupId == group.id && it.deletedAt == null }
            .sortedByDescending { it.date },
        settlements = settlements.filter { it.groupId == group.id }.sortedByDescending { it.date },
    )
}

class GroupsRepository(
    private val source: GroupsDataSource = SupabaseGroupsDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to view groups")
    },
) {
    suspend fun load(): Result<List<GroupSummary>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "groups:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<List<GroupSummary>> = runCatching {
        val groups = source.groups()
        val ids = groups.map { it.id }
        buildGroupSummaries(groups, source.expenses(ids), source.shares(ids), source.settlements(ids), userIdProvider())
    }

    /**
     * Create an equal-split group expense (voice review path). Shares are computed
     * in minor units with the remainder assigned to the payer (app rule); returns
     * the new expense id. Payer defaults to the signed-in user.
     */
    suspend fun createExpense(
        groupId: String,
        title: String,
        amount: Double,
        currency: String,
        date: String,
        memberIds: List<String>,
        payerUserId: String = userIdProvider(),
        categoryId: String? = null,
    ): Result<String> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        require(title.isNotBlank()) { "Title is required" }
        val members = (memberIds + payerUserId).distinct()
        require(members.isNotEmpty()) { "No members to split with" }
        val totalCents = Math.round(amount * 100)
        val perShare = totalCents / members.size
        val remainder = (totalCents - perShare * members.size).toDouble() / 100.0
        val expense = SupabaseProvider.client.postgrest["split_expenses"]
            .insert(GroupExpenseInsert(groupId, payerUserId, title.trim(), amount, currency, date, categoryId = categoryId?.takeIf { it.isNotBlank() }))
            .decodeSingle<GroupExpenseIdRow>()
        // Audit H3: one array insert for all shares (no per-member HTTP loop).
        // Expense+shares still spans two calls; true atomicity needs an RPC (deferred).
        val shareRows = members.map { member ->
            val share = perShare / 100.0 + if (member == payerUserId) remainder else 0.0
            GroupShareInsert(expense.id, groupId, member, share, currency = currency)
        }
        SupabaseProvider.client.postgrest["split_shares"].insert(shareRows) { select() }
            .decodeList<GroupShareInsert>()
        expense.id
    }

    /** Record a settlement payment between two group members (Quick Add / Munim settle_up parity). */
    suspend fun settle(
        groupId: String,
        fromUserId: String,
        toUserId: String,
        amount: Double,
        currency: String,
        date: String,
        notes: String? = null,
    ): Result<String> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        require(fromUserId != toUserId) { "From and to must differ" }
        val row = SupabaseProvider.client.postgrest["settlements"]
            .insert(SettlementInsertRow(groupId, fromUserId, toUserId, amount, currency, date, notes?.takeIf { it.isNotBlank() }, userIdProvider()))
            .decodeSingle<GroupExpenseIdRow>()
        row.id
    }

    /** Hard-delete a settlement row (undo path; settlements have no soft-delete column). */
    suspend fun deleteSettlement(id: String): Result<Unit> = runCatching {
        SupabaseProvider.client.postgrest["settlements"].delete {
            filter {
                eq("id", id)
            }
        }
        Unit
    }

    /** Soft-delete a split expense (undo path). */
    suspend fun deleteExpense(id: String): Result<Unit> = runCatching {
        SupabaseProvider.client.postgrest["split_expenses"].update(
            com.ezfinance.app.data.model.DeletedAtUpdate(java.time.Instant.now().toString()),
        ) {
            filter {
                eq("id", id)
            }
        }
        Unit
    }
}

@kotlinx.serialization.Serializable
private data class GroupExpenseIdRow(val id: String = "")

@kotlinx.serialization.Serializable
private data class GroupExpenseInsert(
    @kotlinx.serialization.SerialName("group_id") val groupId: String,
    @kotlinx.serialization.SerialName("payer_user_id") val payerUserId: String,
    val title: String,
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val amount: Double,
    val currency: String,
    val date: String,
    @kotlinx.serialization.SerialName("split_rule") val splitRule: String = "equal",
    @kotlinx.serialization.SerialName("category_id") val categoryId: String? = null,
)

@kotlinx.serialization.Serializable
private data class SettlementInsertRow(
    @kotlinx.serialization.SerialName("group_id") val groupId: String,
    @kotlinx.serialization.SerialName("from_user_id") val fromUserId: String,
    @kotlinx.serialization.SerialName("to_user_id") val toUserId: String,
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val amount: Double,
    val currency: String,
    val date: String,
    val notes: String? = null,
    @kotlinx.serialization.SerialName("created_by") val createdBy: String,
)

@kotlinx.serialization.Serializable
private data class GroupShareInsert(
    @kotlinx.serialization.SerialName("split_expense_id") val splitExpenseId: String,
    @kotlinx.serialization.SerialName("group_id") val groupId: String,
    @kotlinx.serialization.SerialName("user_id") val userId: String,
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val shareAmount: Double,
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val paidAmount: Double = 0.0,
    val currency: String,
)
