package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {

    @Test
    fun `known hosts map to targets`() {
        assertEquals(DeepLinkTarget.ADD_TRANSACTION, deepLinkTarget("ezfinance://add"))
        assertEquals(DeepLinkTarget.VOICE, deepLinkTarget("ezfinance://voice"))
        assertEquals(DeepLinkTarget.SCAN, deepLinkTarget("ezfinance://scan"))
        assertEquals(DeepLinkTarget.MUNIM, deepLinkTarget("ezfinance://munim"))
        assertEquals(DeepLinkTarget.INBOX, deepLinkTarget("ezfinance://inbox"))
        assertEquals(DeepLinkTarget.INBOX, deepLinkTarget("ezfinance://inbox?tab=detected"))
    }

    @Test
    fun `auth reset and foreign schemes are not deep-link targets`() {
        assertNull(deepLinkTarget("ezfinance://auth/reset?token=abc"))
        assertNull(deepLinkTarget("https://example.com/inbox"))
        assertNull(deepLinkTarget("ezfinance://unknown"))
        assertNull(deepLinkTarget(null))
        assertNull(deepLinkTarget(""))
    }
}
