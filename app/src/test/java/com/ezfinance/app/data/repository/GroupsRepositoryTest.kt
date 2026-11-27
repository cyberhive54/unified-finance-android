package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SettlementRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeGroupsSource(
    private val groups: List<GroupRow>,
    private val expenses: List<SplitExpenseRow>,
    private val shares: List<SplitShareRow>,
    private val settlements: List<SettlementRow>,
) : GroupsDataSource {
    override suspend fun groups() = groups
    override suspend fun expenses(groupIds: List<String>) = expenses.filter { it.groupId in groupIds }
    override suspend fun shares(groupIds: List<String>) = shares.filter { it.groupId in groupIds }
    override suspend fun settlements(groupIds: List<String>) = settlements.filter { it.groupId in groupIds }
}

private fun fixtures() = Triple(
    listOf(
        GroupRow(
            id = "g1", name = "Trip", userId = "me", defaultCurrency = "USD",
            inviteCode = "INVITE-1", memberUserIds = listOf("me", "bob"),
        ),
        GroupRow(
            id = "gone", name = "Deleted", userId = "me", deletedAt = "2026-01-01T00:00:00Z",
        ),
    ),
    listOf(
        SplitExpenseRow("e1", "g1", payerUserId = "me", title = "Dinner", amount = 100.0, currency = "USD", date = "2026-01-05"),
        SplitExpenseRow("e2", "gone", payerUserId = "me", title = "Old", amount = 500.0, currency = "USD"),
    ),
    listOf(
        SplitShareRow("s1", "e1", "g1", userId = "me", shareAmount = 60.0, paidAmount = 100.0, currency = "USD"),
        SplitShareRow("s2", "e1", "g1", userId = "bob", shareAmount = 40.0, currency = "USD"),
    ),
)

class GroupsRepositoryTest {

    @Test
    fun `build summaries uses the balance engine for nets and settle up`() = runBlocking {
        val (groups, expenses, shares) = fixtures()
        val settlements = listOf(SettlementRow("set-1", "g1", "bob", "me", 10.0, "USD"))
        val repo = GroupsRepository(FakeGroupsSource(groups, expenses, shares, settlements)) { "me" }

        val result = repo.load().getOrThrow()
        assertEquals(1, result.size)
        val trip = result.first()
        assertEquals("Trip", trip.name)
        assertEquals("INVITE-1", trip.inviteCode)
        assertEquals(30.0, trip.myNetByCurrency.getValue("USD"), 1e-9)

        val me = trip.memberNets.first { it.memberId == "me" }
        val bob = trip.memberNets.first { it.memberId == "bob" }
        assertEquals(30.0, me.amount, 1e-9)
        assertEquals(-30.0, bob.amount, 1e-9)

        assertEquals(1, trip.suggestions.size)
        assertEquals("bob", trip.suggestions.first().fromUserId)
        assertEquals("me", trip.suggestions.first().toUserId)
        assertEquals(30.0, trip.suggestions.first().amount, 1e-9)
    }

    @Test
    fun `deleted groups and zero nets are omitted`() = runBlocking {
        val (groups, expenses, shares) = fixtures()
        val result = GroupsRepository(FakeGroupsSource(groups, expenses, shares, emptyList())) { "me" }
            .load().getOrThrow()

        assertEquals(1, result.size)
        assertTrue(result.first().memberNets.any { it.memberId == "me" })
        assertTrue(result.first().memberNets.none { kotlin.math.abs(it.amount) < 0.01 })
    }

    @Test
    fun `no groups produces an empty list`() = runBlocking {
        val result = GroupsRepository(FakeGroupsSource(emptyList(), emptyList(), emptyList(), emptyList())) { "me" }
            .load().getOrThrow()
        assertTrue(result.isEmpty())
    }
}
