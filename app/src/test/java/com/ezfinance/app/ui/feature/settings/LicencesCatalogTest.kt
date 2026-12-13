package com.ezfinance.app.ui.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LicencesCatalogTest {

    @Test
    fun `entries are unique and fully labelled`() {
        val names = LICENCE_ENTRIES.map { it.name }
        assertEquals(names.size, names.toSet().size)
        LICENCE_ENTRIES.forEach { entry ->
            assertTrue("${entry.name} version", entry.version.isNotBlank())
            assertTrue("${entry.name} spdx", entry.spdx.isNotBlank())
            assertTrue("${entry.name} summary", entry.summary.isNotBlank())
        }
        assertTrue(LICENCE_ENTRIES.size >= 15)
    }

    @Test
    fun `full-text keys match the declared licence`() {
        LICENCE_ENTRIES.filter { it.spdx == "Apache-2.0" }.forEach { entry ->
            assertEquals("${entry.name} full text", "apache", entry.fullTextKey)
        }
        LICENCE_ENTRIES.filter { it.spdx == "MIT" }.forEach { entry ->
            assertEquals("${entry.name} full text", "mit", entry.fullTextKey)
        }
        val mlKit = LICENCE_ENTRIES.single { it.name.contains("ML Kit") }
        assertEquals("ML Kit Terms of Service", mlKit.spdx)
        assertEquals(null, mlKit.fullTextKey)
    }

    @Test
    fun `key shipped components are listed`() {
        val names = LICENCE_ENTRIES.map { it.name }.toSet()
        assertTrue("Kyant Backdrop" in names)
        assertTrue("Supabase Auth-KT" in names)
        assertTrue("Supabase Postgrest-KT" in names)
        assertTrue("ML Kit Text Recognition" in names)
        assertTrue("Ktor Client OkHttp" in names)
    }
}
