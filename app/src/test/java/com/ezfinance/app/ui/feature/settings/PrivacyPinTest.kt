package com.ezfinance.app.ui.feature.settings

import com.ezfinance.app.data.hashPin
import com.ezfinance.app.data.newPinSalt
import com.ezfinance.app.data.pinMatches
import com.ezfinance.app.data.validatePin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyPinTest {

    @Test
    fun `validatePin accepts 4 to 6 digits only`() {
        assertNull(validatePin("1234"))
        assertNull(validatePin("123456"))
        assertEquals("PIN must be 4 to 6 digits.", validatePin("123"))
        assertEquals("PIN must be 4 to 6 digits.", validatePin("1234567"))
        assertEquals("PIN must contain digits only.", validatePin("12a4"))
    }

    @Test
    fun `salted hash verifies the right pin and rejects others`() {
        val salt = newPinSalt()
        val hash = hashPin("7391", salt)
        assertTrue(pinMatches("7391", salt, hash))
        assertFalse(pinMatches("7392", salt, hash))
        assertFalse(pinMatches("7391", newPinSalt(), hash))
        assertFalse(pinMatches("7391", "", hash))
        assertNotEquals(hashPin("7391", salt), hashPin("7391", newPinSalt()))
    }

    @Test
    fun `friendly photo errors name the signer problem`() {
        assertTrue(friendlyPhotoError(IllegalStateException("Attachments signer must use HTTPS")).contains("isn't set up"))
        assertTrue(friendlyPhotoError(IllegalStateException("Only JPEG, PNG and WebP images are supported")).contains("JPEG"))
        assertEquals("boom", friendlyPhotoError(IllegalStateException("boom")).let { if (it == "boom") "boom" else it })
    }
}
