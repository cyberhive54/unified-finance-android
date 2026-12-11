package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.CategoryInsert
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUpdate
import com.ezfinance.app.data.model.PriorityInsert
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.PriorityUpdate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaxonomyRepositoryTest {

    private class FakeTaxonomySource(
        val categories: MutableList<CategoryRow> = mutableListOf(),
        val priorities: MutableList<PriorityRow> = mutableListOf(),
    ) : TaxonomyDataSource {
        private var seq = 0
        override suspend fun listCategories(userId: String) = categories.toList()
        override suspend fun insertCategory(row: CategoryInsert): CategoryRow {
            val created = CategoryRow(
                id = "cat-${++seq}", userId = row.userId, groupId = row.groupId,
                name = row.name, kind = row.kind, color = row.color, icon = row.icon,
            )
            categories.add(created)
            return created
        }
        override suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow {
            val index = categories.indexOfFirst { it.id == id }.also { check(it >= 0) }
            categories[index] = categories[index].copy(name = row.name, updatedAt = row.updatedAt)
            return categories[index]
        }
        override suspend fun deleteCategory(userId: String, id: String) {
            categories.removeAll { it.id == id }
        }
        override suspend fun listPriorities(userId: String) = priorities.toList()
        override suspend fun insertPriority(row: PriorityInsert): PriorityRow {
            val created = PriorityRow(
                id = "pri-${++seq}", userId = row.userId, name = row.name, rank = row.rank, color = row.color,
            )
            priorities.add(created)
            return created
        }
        override suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow {
            val index = priorities.indexOfFirst { it.id == id }.also { check(it >= 0) }
            priorities[index] = priorities[index].copy(name = row.name)
            return priorities[index]
        }
        override suspend fun deletePriority(userId: String, id: String) {
            priorities.removeAll { it.id == id }
        }
    }

    private fun repository(source: FakeTaxonomySource) = TaxonomyRepository(
        source = source,
        userIdProvider = { "user-1" },
        nowProvider = { "2026-12-11T00:00:00Z" },
    )

    @Test
    fun `seeded names are marked default case-insensitively`() {
        assertTrue(isSeededCategory("Groceries"))
        assertTrue(isSeededCategory(" food "))
        assertFalse(isSeededCategory("Custom"))
    }

    @Test
    fun `category validation matches web limits`() {
        assertEquals("Category name is required.", validateCategoryName(" "))
        assertEquals("Use 50 characters or fewer.", validateCategoryName("x".repeat(51)))
        assertEquals(null, validateCategoryName("Cafes"))
    }

    @Test
    fun `add rename and delete category round-trip`() = runBlocking {
        val source = FakeTaxonomySource()
        val repo = repository(source)
        val created = repo.addCategory("  Cafes ", "expense").getOrThrow()
        assertEquals("Cafes", created.name)
        val renamed = repo.renameCategory(created.id, "Coffee").getOrThrow()
        assertEquals("Coffee", renamed.name)
        assertEquals("2026-12-11T00:00:00Z", renamed.updatedAt)
        repo.deleteCategory(created.id).getOrThrow()
        assertTrue(repo.loadCategories("expense").getOrThrow().isEmpty())
    }

    @Test
    fun `personal categories filter by kind and exclude group rows`() = runBlocking {
        val source = FakeTaxonomySource(
            categories = mutableListOf(
                CategoryRow(id = "1", name = "Zeta", kind = "expense"),
                CategoryRow(id = "2", name = "alpha", kind = "expense"),
                CategoryRow(id = "3", name = "Salary", kind = "income"),
                CategoryRow(id = "4", name = "Shared", kind = "expense", groupId = "g1"),
            ),
        )
        val repo = repository(source)
        assertEquals(listOf("alpha", "Zeta"), repo.loadCategories("expense").getOrThrow().map { it.name })
        assertEquals(listOf("Salary"), repo.loadCategories("income").getOrThrow().map { it.name })
    }

    @Test
    fun `priorities seed web defaults when empty`() = runBlocking {
        val source = FakeTaxonomySource()
        val loaded = repository(source).loadPriorities().getOrThrow()
        assertEquals(listOf("Low", "Medium", "High", "Critical"), loaded.map { it.name })
        assertEquals(listOf(1, 2, 3, 4), loaded.map { it.rank })
        // Second load does not duplicate.
        assertEquals(4, repository(source).loadPriorities().getOrThrow().size)
    }

    @Test
    fun `next rank is max plus one even after a middle deletion`() {
        val priorities = listOf(
            PriorityRow(id = "1", name = "Low", rank = 1),
            PriorityRow(id = "3", name = "High", rank = 3),
        )
        assertEquals(4, nextPriorityRank(priorities))
        assertEquals(1, nextPriorityRank(emptyList()))
    }

    @Test
    fun `add priority validates and ranks`() = runBlocking {
        val source = FakeTaxonomySource(
            priorities = mutableListOf(PriorityRow(id = "1", userId = "user-1", name = "Low", rank = 1)),
        )
        val repo = repository(source)
        assertTrue(repo.addPriority(" ").isFailure)
        val created = repo.addPriority("Urgent").getOrThrow()
        assertEquals(2, created.rank)
    }
}
