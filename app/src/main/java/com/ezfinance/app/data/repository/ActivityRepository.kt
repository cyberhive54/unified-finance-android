package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.NotificationReadUpdate
import com.ezfinance.app.data.model.NotificationRow
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import java.time.Instant

/** Settings notification categories (web parity): expenses/settlements/comments/members/other. */
fun notificationCategory(kind: String): String {
    val k = kind.lowercase()
    return when {
        "settl" in k -> "settlements"
        "comment" in k -> "comments"
        "member" in k -> "members"
        "expense" in k -> "expenses"
        else -> "other"
    }
}

/** Unread first, then newest first (plan §4 bell view). */
fun sortNotifications(rows: List<NotificationRow>): List<NotificationRow> =
    rows.sortedWith(
        compareBy<NotificationRow> { if (it.readAt == null) 0 else 1 }
            .thenByDescending { it.createdAt },
    )

fun unreadCount(rows: List<NotificationRow>): Int = rows.count { it.readAt == null }

data class ActivityFeed(
    val rows: List<ActivityRow>,
    /** Count per notification category, for History selector badges. */
    val categoryCounts: Map<String, Int>,
)

fun buildActivityFeed(rows: List<ActivityRow>): ActivityFeed {
    val sorted = rows.sortedByDescending { it.createdAt }
    return ActivityFeed(
        rows = sorted,
        categoryCounts = sorted.groupingBy { notificationCategory(it.kind) }.eachCount(),
    )
}

interface ActivityDataSource {
    suspend fun notifications(userId: String): List<NotificationRow>
    suspend fun markNotificationRead(userId: String, id: String, readAt: String)
    suspend fun activity(userId: String, groupId: String?): List<ActivityRow>
}

class SupabaseActivityDataSource : ActivityDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun notifications(userId: String): List<NotificationRow> =
        fetchAllPages { from, to -> postgrest["notifications"].select {
            filter { eq("user_id", userId) }
            order("created_at", Order.DESCENDING)
            range(from, to)
        }.decodeList() }

    override suspend fun markNotificationRead(userId: String, id: String, readAt: String) {
        postgrest["notifications"].update(NotificationReadUpdate(readAt)) {
            filter {
                eq("user_id", userId)
                eq("id", id)
            }
        }
    }

    override suspend fun activity(userId: String, groupId: String?): List<ActivityRow> =
        fetchAllPages { from, to -> postgrest["activity"].select {
            filter {
                if (groupId != null) {
                    eq("group_id", groupId)
                } else {
                    eq("user_id", userId)
                }
            }
            order("created_at", Order.DESCENDING)
            range(from, to)
        }.decodeList() }
}

class ActivityRepository(
    private val source: ActivityDataSource = SupabaseActivityDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to view activity")
    },
    private val now: () -> String = { Instant.now().toString() },
) {
    suspend fun loadNotifications(): Result<List<NotificationRow>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "notifications:$uid") { loadNotificationsUncached() }
    }

    private suspend fun loadNotificationsUncached(): Result<List<NotificationRow>> = runCatching {
        sortNotifications(source.notifications(userIdProvider()))
    }

    suspend fun unreadCount(): Int =
        runCatching { unreadCount(source.notifications(userIdProvider())) }.getOrDefault(0)

    suspend fun markRead(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.markNotificationRead(userIdProvider(), id, now())
    }

    suspend fun markAllRead(ids: List<String>): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val at = now()
        ids.forEach { source.markNotificationRead(userId, it, at) }
    }

    /** Full audit feed; with [groupId], only that group's events (RLS also enforces membership). */
    suspend fun loadActivity(groupId: String? = null): Result<ActivityFeed> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "activity:$uid:$groupId") { loadActivityUncached(groupId) }
    }

    private suspend fun loadActivityUncached(groupId: String? = null): Result<ActivityFeed> = runCatching {
        buildActivityFeed(source.activity(userIdProvider(), groupId))
    }
}
