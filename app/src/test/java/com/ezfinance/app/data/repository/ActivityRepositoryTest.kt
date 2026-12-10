package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.NotificationRow
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityRepositoryTest {

    private fun notification(id: String, createdAt: String, readAt: String? = null) =
        NotificationRow(id = id, userId = "u1", kind = "expense", title = "t", createdAt = createdAt, readAt = readAt)

    @Test
    fun `kinds map to the five settings categories`() {
        assertEquals("expenses", notificationCategory("expense_created"))
        assertEquals("settlements", notificationCategory("settlement_recorded"))
        assertEquals("comments", notificationCategory("comment_added"))
        assertEquals("members", notificationCategory("member_joined"))
        assertEquals("other", notificationCategory("budget_rolled_over"))
    }

    @Test
    fun `unread first then newest`() {
        val sorted = sortNotifications(
            listOf(
                notification("a", "2026-12-01T00:00:00Z"),
                notification("b", "2026-12-03T00:00:00Z", readAt = "2026-12-04T00:00:00Z"),
                notification("c", "2026-12-02T00:00:00Z"),
            ),
        )
        assertEquals(listOf("c", "a", "b"), sorted.map { it.id })
    }

    @Test
    fun `feed sorts newest first and counts categories`() {
        val feed = buildActivityFeed(
            listOf(
                ActivityRow("1", "expense_created", "s", "2026-12-01T00:00:00Z"),
                ActivityRow("2", "comment_added", "s", "2026-12-02T00:00:00Z"),
                ActivityRow("3", "expense_edited", "s", "2026-12-03T00:00:00Z"),
            ),
        )
        assertEquals(listOf("3", "2", "1"), feed.rows.map { it.id })
        assertEquals(mapOf("expenses" to 2, "comments" to 1), feed.categoryCounts)
    }
}
