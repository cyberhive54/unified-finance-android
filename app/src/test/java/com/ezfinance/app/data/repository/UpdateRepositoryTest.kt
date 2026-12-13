package com.ezfinance.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRepositoryTest {

    private val sha = "a".repeat(64)

    @Test
    fun `valid manifest parses fully`() {
        val json = """{"configured":true,"versionCode":42,"versionName":"1.4.0",""" +
            """"apkUrl":"https://example.com/app.apk","sha256":"$sha",""" +
            """"sizeBytes":51000000,"changelog":"Bug fixes","publishedAt":"2026-12-13T00:00:00Z"}"""
        val manifest = parseUpdateManifest(json).getOrThrow()
        assertEquals(42L, manifest.versionCode)
        assertEquals("1.4.0", manifest.versionName)
        assertEquals("https://example.com/app.apk", manifest.apkUrl)
        assertEquals(sha, manifest.sha256)
        assertEquals(51_000_000L, manifest.sizeBytes)
        assertEquals("Bug fixes", manifest.changelog)
    }

    @Test
    fun `unconfigured and malformed manifests fail safely`() {
        assertEquals(
            "unconfigured",
            parseUpdateManifest("""{"configured":false}""").exceptionOrNull()?.message,
        )
        assertTrue(parseUpdateManifest("""{"versionCode":1,"apkUrl":"http://x/y.apk","sha256":"$sha"}""").isFailure)
        assertTrue(parseUpdateManifest("""{"versionCode":1,"apkUrl":"https://x/y.apk","sha256":"zz"}""").isFailure)
        assertTrue(parseUpdateManifest("""{"apkUrl":"https://x/y.apk","sha256":"$sha"}""").isFailure)
    }

    @Test
    fun `version comparison is strict`() {
        assertTrue(isNewerVersion(41, 42))
        assertFalse(isNewerVersion(42, 42))
        assertFalse(isNewerVersion(43, 42))
    }

    @Test
    fun `auto check honours toggle and the daily throttle`() {
        val day = 86_400_000L
        assertFalse(shouldAutoCheck(0L, 10 * day, enabled = false))
        assertTrue(shouldAutoCheck(0L, 10 * day, enabled = true))
        assertFalse(shouldAutoCheck(10 * day, 10 * day + day - 1, enabled = true))
        assertTrue(shouldAutoCheck(10 * day, 11 * day, enabled = true))
    }

    @Test
    fun `sha256 helpers match the known vector and normalize`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Hex("abc".toByteArray()),
        )
        assertTrue(sha256Matches("abc".toByteArray(), "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"))
        assertFalse(sha256Matches("abd".toByteArray(), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
        assertEquals("ABCD12", normalizeFingerprint("ab:CD:12 "))
    }
}
