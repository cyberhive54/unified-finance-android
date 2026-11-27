package com.ezfinance.app.data

import com.ezfinance.app.data.model.Session
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeAuthSource(
    private val signInResult: Result<Session> = Result.success(Session("user-1", "a@b.com")),
    private val signUpResult: Result<Session> = Result.success(Session("user-1", "a@b.com")),
    private val signOutResult: Result<Unit> = Result.success(Unit),
    private val resetResult: Result<Unit> = Result.success(Unit),
) : AuthSource {
    var signInCalls = 0
        private set

    override suspend fun signIn(email: String, password: String): Result<Session> {
        signInCalls++
        return signInResult
    }

    override suspend fun signUp(email: String, password: String): Result<Session> = signUpResult
    override suspend fun signOut(): Result<Unit> = signOutResult
    override suspend fun sendPasswordReset(email: String): Result<Unit> = resetResult
    override suspend fun updatePassword(password: String): Result<Unit> = Result.success(Unit)
    override fun currentSession(): Session? = null
    override fun sessionFlow() = flowOf<Session?>(null)
}

class SessionRepositoryTest {

    @Test
    fun `invalid credentials are rejected before any network call`() = runBlocking {
        val source = FakeAuthSource()
        val repo = SessionRepository(source)

        val badEmail = repo.signIn("not-an-email", "secret")
        assertTrue(badEmail is AuthOutcome.Failure)
        assertEquals(AuthFailure.INVALID_INPUT, (badEmail as AuthOutcome.Failure).reason)
        assertEquals(0, source.signInCalls)

        val blankPassword = repo.signIn("a@b.com", " ")
        assertEquals(AuthFailure.INVALID_INPUT, (blankPassword as AuthOutcome.Failure).reason)
        assertEquals(0, source.signInCalls)
    }

    @Test
    fun `sign in maps a successful source result to a domain session`() = runBlocking {
        val repo = SessionRepository(FakeAuthSource())
        val outcome = repo.signIn(" a@b.com ", "secret")
        assertTrue(outcome is AuthOutcome.Success)
        assertEquals(Session("user-1", "a@b.com"), (outcome as AuthOutcome.Success).value)
    }

    @Test
    fun `source errors become typed outcomes with detail`() = runBlocking {
        val source = FakeAuthSource(signInResult = Result.failure(RuntimeException("network unavailable")))
        val outcome = SessionRepository(source).signIn("a@b.com", "secret")
        assertTrue(outcome is AuthOutcome.Failure)
        val failure = outcome as AuthOutcome.Failure
        assertEquals(AuthFailure.NETWORK, failure.reason)
        assertEquals("network unavailable", failure.detail)
    }

    @Test
    fun `sign up and password reset validate the email`() = runBlocking {
        val repo = SessionRepository(FakeAuthSource())
        assertEquals(
            AuthFailure.INVALID_INPUT,
            (repo.signUp("bad", "secret") as AuthOutcome.Failure).reason,
        )
        assertEquals(
            AuthFailure.INVALID_INPUT,
            (repo.sendPasswordReset("bad") as AuthOutcome.Failure).reason,
        )
        assertTrue(repo.sendPasswordReset("a@b.com") is AuthOutcome.Success)
    }

    @Test
    fun `sign out failure is surfaced and current session can be absent`() = runBlocking {
        val source = FakeAuthSource(signOutResult = Result.failure(RuntimeException("boom")))
        val repo = SessionRepository(source)
        assertEquals(AuthFailure.UNKNOWN, (repo.signOut() as AuthOutcome.Failure).reason)
        assertNull(repo.currentSession())
    }

    @Test
    fun `error mapping covers missing configuration and known auth codes by name`() {
        assertEquals(
            AuthFailure.NOT_CONFIGURED,
            mapAuthFailure(IllegalStateException("Supabase credentials missing")),
        )
        assertEquals(AuthFailure.NETWORK, mapAuthFailure(RuntimeException("Request timeout")))
        assertEquals(AuthFailure.UNKNOWN, mapAuthFailure(RuntimeException("something odd")))
    }
}
