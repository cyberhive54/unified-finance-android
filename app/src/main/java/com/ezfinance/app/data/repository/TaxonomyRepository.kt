package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.CategoryInsert
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUpdate
import com.ezfinance.app.data.model.PriorityInsert
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.PriorityUpdate
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import java.time.Instant

/** Names shipped by supabase/seed.sql — surfaced as Default, not deletable-by-default (web parity). */
val SEEDED_CATEGORY_NAMES = setOf(
    "groceries", "salary", "rent", "utilities", "dining", "transport", "freelance", "food", "travel",
)

fun isSeededCategory(name: String): Boolean = name.trim().lowercase() in SEEDED_CATEGORY_NAMES

fun validateCategoryName(name: String): String? = when {
    name.isBlank() -> "Category name is required."
    name.trim().length > 50 -> "Use 50 characters or fewer."
    else -> null
}

fun validatePriorityName(name: String): String? = when {
    name.isBlank() -> "Name is required."
    name.trim().length > 40 -> "Use 40 characters or fewer."
    else -> null
}

data class PrioritySeed(val name: String, val rank: Int, val color: String)

/** Web's built-in priorities, created on first load when the user has none. */
val DEFAULT_PRIORITIES = listOf(
    PrioritySeed("Low", 1, "var(--success)"),
    PrioritySeed("Medium", 2, "var(--warning)"),
    PrioritySeed("High", 3, "var(--accent)"),
    PrioritySeed("Critical", 4, "var(--destructive)"),
)

/**
 * Next free rank. Web uses count+1, which can collide after a middle deletion;
 * max+1 is identical in the no-deletion case and never collides.
 */
fun nextPriorityRank(priorities: List<PriorityRow>): Int =
    (priorities.maxOfOrNull { it.rank } ?: 0) + 1

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface TaxonomyDataSource {
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun insertCategory(row: CategoryInsert): CategoryRow
    suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow
    suspend fun deleteCategory(userId: String, id: String)
    suspend fun listPriorities(userId: String): List<PriorityRow>
    suspend fun insertPriority(row: PriorityInsert): PriorityRow
    suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow
    suspend fun deletePriority(userId: String, id: String)
}

class SupabaseTaxonomyDataSource : TaxonomyDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun listCategories(userId: String): List<CategoryRow> =
        fetchAllPages { from, to -> postgrest["categories"].select {

            filter { eq("user_id", userId) }
            order("id", Order.ASCENDING)
            range(from, to)
        }.decodeList<CategoryRow>() }

    override suspend fun insertCategory(row: CategoryInsert): CategoryRow =
        postgrest["categories"].insert(row) { select() }.decodeSingle<CategoryRow>()

    override suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow =
        postgrest["categories"].update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<CategoryRow>()

    override suspend fun deleteCategory(userId: String, id: String) {
        postgrest["categories"].delete {
            filter { eq("id", id); eq("user_id", userId) }
        }
    }

    override suspend fun listPriorities(userId: String): List<PriorityRow> =
        fetchAllPages { from, to -> postgrest["priorities"].select {

            filter { eq("user_id", userId) }
            order("rank", Order.ASCENDING)
            range(from, to)
        }.decodeList<PriorityRow>() }

    override suspend fun insertPriority(row: PriorityInsert): PriorityRow =
        postgrest["priorities"].insert(row) { select() }.decodeSingle<PriorityRow>()

    override suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow =
        postgrest["priorities"].update(row) {
            filter { eq("id", id); eq("user_id", userId) }
            select()
        }.decodeSingle<PriorityRow>()

    override suspend fun deletePriority(userId: String, id: String) {
        postgrest["priorities"].delete {
            filter { eq("id", id); eq("user_id", userId) }
        }
    }
}

class TaxonomyRepository(
    private val source: TaxonomyDataSource = SupabaseTaxonomyDataSource(),
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to manage categories")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    /** Personal categories only (group_id null), sorted by name within [kind]. */
    suspend fun loadCategories(kind: String): Result<List<CategoryRow>> = runCatching {
        source.listCategories(userIdProvider())
            .filter { it.groupId == null && it.kind == kind }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun addCategory(name: String, kind: String): Result<CategoryRow> = runCatching {
        validateCategoryName(name)?.let { error(it) }
        source.insertCategory(
            CategoryInsert(userId = userIdProvider(), name = name.trim(), kind = kind),
        )
    }

    suspend fun renameCategory(id: String, name: String): Result<CategoryRow> = runCatching {
        validateCategoryName(name)?.let { error(it) }
        source.updateCategory(userIdProvider(), id, CategoryUpdate(name.trim(), nowProvider()))
    }

    suspend fun deleteCategory(id: String): Result<Unit> = runCatching {
        source.deleteCategory(userIdProvider(), id)
    }

    /** Raw list without seeding (settings-menu summary counts must not write). */
    suspend fun peekPriorities(): Result<List<PriorityRow>> = runCatching {
        source.listPriorities(userIdProvider()).sortedBy { it.rank }
    }

    /** Seeds the web defaults on first load when the user has no priorities yet. */
    suspend fun loadPriorities(): Result<List<PriorityRow>> = runCatching {
        val userId = userIdProvider()
        val existing = source.listPriorities(userId)
        if (existing.isNotEmpty()) {
            existing.sortedBy { it.rank }
        } else {
            DEFAULT_PRIORITIES.forEach { seed ->
                source.insertPriority(PriorityInsert(userId, seed.name, seed.rank, seed.color))
            }
            source.listPriorities(userId).sortedBy { it.rank }
        }
    }

    suspend fun addPriority(name: String): Result<PriorityRow> = runCatching {
        validatePriorityName(name)?.let { error(it) }
        val userId = userIdProvider()
        val rank = nextPriorityRank(source.listPriorities(userId))
        source.insertPriority(PriorityInsert(userId, name.trim(), rank, "var(--accent)"))
    }

    suspend fun renamePriority(id: String, name: String): Result<PriorityRow> = runCatching {
        validatePriorityName(name)?.let { error(it) }
        source.updatePriority(userIdProvider(), id, PriorityUpdate(name.trim(), nowProvider()))
    }

    suspend fun deletePriority(id: String): Result<Unit> = runCatching {
        source.deletePriority(userIdProvider(), id)
    }
}
