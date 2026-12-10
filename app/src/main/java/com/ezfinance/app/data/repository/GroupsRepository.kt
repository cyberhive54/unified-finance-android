package com.ezfinance.app.data.repository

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
    suspend fun load(): Result<List<GroupSummary>> = runCatching {
        val groups = source.groups()
        val ids = groups.map { it.id }
        buildGroupSummaries(groups, source.expenses(ids), source.shares(ids), source.settlements(ids), userIdProvider())
    }
}
