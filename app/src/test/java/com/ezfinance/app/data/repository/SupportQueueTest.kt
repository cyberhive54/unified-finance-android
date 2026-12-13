package com.ezfinance.app.data.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportQueueTest {

    private fun entry(id: String, attempts: Int = 0) = SupportQueueEntry(
        id = id,
        userId = "user-1",
        source = "request",
        type = "bug",
        subject = "Subject $id",
        details = "Details $id",
        appVersion = "1.0 (1)",
        deviceModel = "Pixel 8",
        createdAt = "2026-12-13T00:00:00Z",
        attempts = attempts,
    )

    @Test
    fun `form validation covers blank and length limits`() {
        assertEquals("Add a subject so the request is easy to find.", validateSupportForm("", "details"))
        assertEquals("Add a few details so we can help.", validateSupportForm("Subject", "  "))
        assertTrue(validateSupportForm("x".repeat(201), "details")!!.startsWith("Subject is too long"))
        assertTrue(validateSupportForm("Subject", "x".repeat(5001))!!.startsWith("Details are too long"))
        assertNull(validateSupportForm("Subject", "Some details"))
    }

    @Test
    fun `entry survives JSON round trip`() {
        val original = entry("abc").copy(
            screenshotFile = "shot-1.jpg",
            screenshotMime = "image/jpeg",
            attempts = 2,
            lastError = "timeout",
        )
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<SupportQueueEntry>(json.encodeToString(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `flush sends in order and stops at first failure`() = runBlocking {
        val seen = mutableListOf<String>()
        val entries = listOf(entry("a"), entry("b"), entry("c"))
        val (remaining, sent) = flushSupportQueue(entries) { e ->
            seen += e.id
            if (e.id == "b") Result.failure(IllegalStateException("boom")) else Result.success(Unit)
        }
        assertEquals(1, sent)
        assertEquals(listOf("a", "b"), seen)
        assertEquals(listOf("b", "c"), remaining.map { it.id })
        assertEquals(1, remaining[0].attempts)
        assertEquals("boom", remaining[0].lastError)
        assertEquals(0, remaining[1].attempts)
    }

    @Test
    fun `flush of empty queue sends nothing`() = runBlocking {
        val (remaining, sent) = flushSupportQueue(emptyList()) { Result.success(Unit) }
        assertEquals(0, sent)
        assertTrue(remaining.isEmpty())
    }

    @Test
    fun `screenshot mime gate accepts only jpeg png webp`() {
        assertTrue(validScreenshotMime("image/jpeg"))
        assertTrue(validScreenshotMime("image/png"))
        assertTrue(validScreenshotMime("image/webp"))
        assertTrue(!validScreenshotMime("image/gif"))
        assertTrue(!validScreenshotMime("application/pdf"))
    }
}
