package com.ezfinance.app.data.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RepoCacheTest {

    @Before
    fun setUp() {
        RepoCache.clear()
    }

    @Test
    fun `freshness boundary is exclusive at TTL`() {
        assertTrue(RepoCache.isFresh(storedAtMs = 1_000, nowMs = 1_000 + RepoCache.TTL_MS - 1))
        assertFalse(RepoCache.isFresh(storedAtMs = 1_000, nowMs = 1_000 + RepoCache.TTL_MS))
    }

    @Test
    fun `cached value is served without re-running the loader`() = runBlocking {
        var calls = 0
        val loader: suspend () -> Result<String> = {
            calls++
            Result.success("value-$calls")
        }
        val first = RepoCache.cached(enabled = true, key = "k1") { loader() }
        val second = RepoCache.cached(enabled = true, key = "k1") { loader() }
        assertEquals("value-1", first.getOrThrow())
        assertEquals("value-1", second.getOrThrow())
        assertEquals(1, calls)
    }

    @Test
    fun `disabled cache always runs the loader`() = runBlocking {
        var calls = 0
        val loader: suspend () -> Result<String> = {
            calls++
            Result.success("value-$calls")
        }
        RepoCache.cached(enabled = false, key = "k2") { loader() }
        val second = RepoCache.cached(enabled = false, key = "k2") { loader() }
        assertEquals("value-2", second.getOrThrow())
        assertEquals(2, calls)
    }

    @Test
    fun `invalidateAll forces a reload`() = runBlocking {
        var calls = 0
        val loader: suspend () -> Result<String> = {
            calls++
            Result.success("value-$calls")
        }
        RepoCache.cached(enabled = true, key = "k3") { loader() }
        RepoCache.invalidateAll()
        val after = RepoCache.cached(enabled = true, key = "k3") { loader() }
        assertEquals("value-2", after.getOrThrow())
    }

    @Test
    fun `failures are not cached`() = runBlocking {
        var calls = 0
        val failing: suspend () -> Result<String> = {
            calls++
            Result.failure(IllegalStateException("boom"))
        }
        RepoCache.cached(enabled = true, key = "k4") { failing() }
        val retry = RepoCache.cached(enabled = true, key = "k4") {
            calls++
            Result.success("recovered-$calls")
        }
        assertEquals("recovered-2", retry.getOrThrow())
    }
}
