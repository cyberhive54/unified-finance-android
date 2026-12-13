package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureAppFilterTest {

    @Test
    fun `nothing is heard until the user enables the app`() {
        assertFalse(shouldListenToPackage("com.phonepe.app", emptySet()))
        assertFalse(shouldListenToPackage("com.phonepe.app", setOf("com.paytm.android.app")))
        assertTrue(shouldListenToPackage("com.phonepe.app", setOf("com.phonepe.app")))
    }

    @Test
    fun `toggle helpers add and remove package sets`() {
        val base = setOf("a")
        assertEquals(setOf("a", "b", "c"), withPackagesEnabled(base, setOf("b", "c"), enabled = true))
        assertEquals(setOf("a"), withPackagesEnabled(setOf("a", "b"), setOf("b", "c"), enabled = false))
        assertEquals(base, withPackagesEnabled(base, emptySet(), enabled = true))
    }

    @Test
    fun `catalogue is unique, grouped and labelled`() {
        val packages = CURATED_FINANCE_APPS.map { it.packageName }
        assertEquals(packages.size, packages.toSet().size)
        assertTrue(CURATED_FINANCE_APPS.size >= 8)
        CURATED_FINANCE_APPS.forEach { app ->
            assertTrue("${app.packageName} label", app.fallbackLabel.isNotBlank())
            assertTrue("${app.packageName} group", app.group in FINANCE_APP_GROUPS)
        }
        assertTrue(FINANCE_APP_GROUPS.contains(FINANCE_GROUP_BANKS))
        assertTrue(FINANCE_APP_GROUPS.contains(FINANCE_GROUP_UPI))
    }
}
