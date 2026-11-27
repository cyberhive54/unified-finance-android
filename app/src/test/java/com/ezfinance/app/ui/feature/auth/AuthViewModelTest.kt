package com.ezfinance.app.ui.feature.auth

import com.ezfinance.app.data.AuthFailure
import com.ezfinance.app.data.AuthOutcome
import com.ezfinance.app.data.model.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthViewModelTest {

    @Test
    fun `login form requires a valid email and a password`() {
        assertNull(validateLogin("a@b.com", "secret"))
        assertEquals(AuthFailure.INVALID_INPUT, validateLogin("bad", "secret"))
        assertEquals(AuthFailure.INVALID_INPUT, validateLogin("a@b.com", " "))
    }

    @Test
    fun `reset form requires matching non blank passwords`() {
        assertNull(validateReset("secret123", "secret123"))
        assertEquals(AuthFailure.INVALID_INPUT, validateReset("secret123", "different"))
        assertEquals(AuthFailure.INVALID_INPUT, validateReset("", ""))
    }

    @Test
    fun `success outcome clears loading and records the message`() {
        val state = AuthUiState(isLoading = true, failure = AuthFailure.NETWORK)
        val next = applyOutcome(
            state,
            AuthOutcome.Success(Session("user-1", "a@b.com")),
            "Signed in",
        )
        assertEquals(false, next.isLoading)
        assertNull(next.failure)
        assertEquals("Signed in", next.message)
    }

    @Test
    fun `failure outcome exposes the typed reason and detail`() {
        val next = applyOutcome(
            AuthUiState(isLoading = true),
            AuthOutcome.Failure(AuthFailure.INVALID_CREDENTIALS, "invalid login credentials"),
            "Signed in",
        )
        assertEquals(false, next.isLoading)
        assertEquals(AuthFailure.INVALID_CREDENTIALS, next.failure)
        assertEquals("invalid login credentials", next.message)
    }
}
