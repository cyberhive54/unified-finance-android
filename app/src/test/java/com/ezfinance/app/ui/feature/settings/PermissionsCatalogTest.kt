package com.ezfinance.app.ui.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionsCatalogTest {

    @Test
    fun `catalogue ids are unique and every entry explains why and impact`() {
        val ids = PERMISSION_CATALOGUE.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        PERMISSION_CATALOGUE.forEach { entry ->
            assertTrue("${entry.id} why", entry.why.isNotBlank())
            assertTrue("${entry.id} ifOff", entry.ifOff.isNotBlank())
            assertTrue("${entry.id} group", entry.group.isNotBlank())
        }
    }

    @Test
    fun `runtime entries carry request permissions, special entries carry a manage route`() {
        PERMISSION_CATALOGUE.filter { it.kind == PermKind.RUNTIME }.forEach { entry ->
            assertTrue("${entry.id} runtime permissions", entry.runtimePermissions.isNotEmpty())
        }
        PERMISSION_CATALOGUE.filter { it.kind == PermKind.SPECIAL }.forEach { entry ->
            assertTrue("${entry.id} manage action", entry.manageAction != ManageAction.NONE)
        }
    }

    @Test
    fun `protection labels use the base level only`() {
        assertEquals("Normal", protectionLabel(0))
        assertEquals("Runtime", protectionLabel(1))
        assertEquals("Signature", protectionLabel(2))
        assertEquals("Runtime", protectionLabel(0x11))
        assertEquals("Other", protectionLabel(-1))
    }

    @Test
    fun `short names and status labels are stable`() {
        assertEquals("Read sms", permissionShortName("android.permission.READ_SMS"))
        assertEquals("Granted", permStatusLabel(PermStatus.GRANTED))
        assertEquals("Not asked yet", permStatusLabel(PermStatus.NOT_ASKED))
        assertEquals("Permanently denied", permStatusLabel(PermStatus.PERMANENTLY_DENIED))
        assertEquals("On", permStatusLabel(PermStatus.ON))
    }
}
