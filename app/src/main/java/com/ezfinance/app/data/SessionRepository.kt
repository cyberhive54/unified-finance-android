package com.ezfinance.app.data

import com.ezfinance.app.data.model.Session
import com.ezfinance.app.data.model.toDomain
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.HttpRequestException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Thin seam so the repository can be unit-tested with a fake auth source. */
interface AuthSource {
    suspend fun signIn(email: String, password: String): Result<Session>
    suspend fun signUp(email: String, password: String): Result<Session>
    suspend fun signOut(): Result<Unit>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    suspend fun updatePassword(password: String): Result<Unit>
    fun currentSession(): Session?
    fun sessionFlow(): Flow<Session?>
}

/**
 * Real Supabase implementation. API names are from supabase-kt 3.9.0 sources:
 * `supabase.auth`, `signInWith`, `signUpWith`, `resetPasswordForEmail`, `signOut`.
 */
class SupabaseAuthSource : AuthSource {
    private val auth get() = SupabaseProvider.client.auth

    override suspend fun signIn(email: String, password: String): Result<Session> = runCatching {
        val emailAddress = email
        val secret = password
        auth.signInWith(Email) {
            this.email = emailAddress
            this.password = secret
        }
        auth.currentSessionOrNull()?.toDomain() ?: error("Sign-in completed without a session")
    }

    override suspend fun signUp(email: String, password: String): Result<Session> = runCatching {
        val emailAddress = email
        val secret = password
        val user = auth.signUpWith(Email) {
            this.email = emailAddress
            this.password = secret
        }
        // Dev Supabase has confirmation disabled, so signup signs in immediately.
        auth.currentSessionOrNull()?.toDomain()
            ?: Session(userId = user?.id.orEmpty(), email = user?.email ?: emailAddress)
    }

    override suspend fun signOut(): Result<Unit> = runCatching { auth.signOut() }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        auth.resetPasswordForEmail(email = email, redirectUrl = SupabaseProvider.RESET_REDIRECT)
    }

    override suspend fun updatePassword(password: String): Result<Unit> = try {
        @Suppress("UNUSED_EXPRESSION")
        auth.updateUser { this.password = password }
        Result.success(Unit)
    } catch (error: Throwable) {
        Result.failure(error)
    }

    override fun currentSession(): Session? = auth.currentSessionOrNull()?.toDomain()

    override fun sessionFlow(): Flow<Session?> = auth.sessionStatus.map { status ->
        when (status) {
            is SessionStatus.Authenticated -> status.session.toDomain()
            else -> null
        }
    }
}

enum class AuthFailure {
    NOT_CONFIGURED,
    INVALID_INPUT,
    INVALID_CREDENTIALS,
    EMAIL_IN_USE,
    WEAK_PASSWORD,
    NETWORK,
    UNKNOWN,
}

sealed interface AuthOutcome<out T> {
    data class Success<T>(val value: T) : AuthOutcome<T>
    data class Failure(val reason: AuthFailure, val detail: String? = null) : AuthOutcome<Nothing>
}

val EMAIL_REGEX = Regex("^[A-Za-z0-9+._%\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

fun validateCredentials(email: String, password: String): AuthFailure? = when {
    !EMAIL_REGEX.matches(email.trim()) -> AuthFailure.INVALID_INPUT
    password.isBlank() -> AuthFailure.INVALID_INPUT
    else -> null
}

/** Pure mapping from SDK exceptions to the failure set the UI can render. */
fun mapAuthFailure(error: Throwable): AuthFailure = when (error) {
    is AuthRestException -> when (error.errorCode) {
        AuthErrorCode.InvalidCredentials -> AuthFailure.INVALID_CREDENTIALS
        AuthErrorCode.EmailExists, AuthErrorCode.UserAlreadyExists -> AuthFailure.EMAIL_IN_USE
        AuthErrorCode.WeakPassword -> AuthFailure.WEAK_PASSWORD
        AuthErrorCode.EmailAddressInvalid, AuthErrorCode.ValidationFailed -> AuthFailure.INVALID_INPUT
        AuthErrorCode.RequestTimeout -> AuthFailure.NETWORK
        else -> AuthFailure.UNKNOWN
    }
    is HttpRequestException -> AuthFailure.NETWORK
    is IllegalArgumentException -> when {
        error.message?.contains("credentials missing", ignoreCase = true) == true -> AuthFailure.NOT_CONFIGURED
        else -> AuthFailure.INVALID_INPUT
    }
    is IllegalStateException -> when {
        error.message?.contains("credentials missing", ignoreCase = true) == true -> AuthFailure.NOT_CONFIGURED
        else -> AuthFailure.UNKNOWN
    }
    else -> when {
        error.message?.contains("network", ignoreCase = true) == true -> AuthFailure.NETWORK
        error.message?.contains("timeout", ignoreCase = true) == true -> AuthFailure.NETWORK
        else -> AuthFailure.UNKNOWN
    }
}

/** All auth operations return typed outcomes; no exception escapes to the UI. */
class SessionRepository(private val source: AuthSource = SupabaseAuthSource()) {

    val sessionFlow: Flow<Session?> get() = source.sessionFlow()

    fun currentSession(): Session? = source.currentSession()

    suspend fun signIn(email: String, password: String): AuthOutcome<Session> {
        validateCredentials(email, password)?.let { return AuthOutcome.Failure(it) }
        return call { source.signIn(email.trim(), password) }
    }

    suspend fun signUp(email: String, password: String): AuthOutcome<Session> {
        validateCredentials(email, password)?.let { return AuthOutcome.Failure(it) }
        return call { source.signUp(email.trim(), password) }
    }

    suspend fun signOut(): AuthOutcome<Unit> = call { source.signOut() }

    suspend fun updatePassword(password: String): AuthOutcome<Unit> {
        if (password.isBlank()) return AuthOutcome.Failure(AuthFailure.INVALID_INPUT)
        return call { source.updatePassword(password) }
    }

    suspend fun sendPasswordReset(email: String): AuthOutcome<Unit> {
        if (!EMAIL_REGEX.matches(email.trim())) return AuthOutcome.Failure(AuthFailure.INVALID_INPUT)
        return call { source.sendPasswordReset(email.trim()) }
    }

    private suspend fun <T> call(block: suspend () -> Result<T>): AuthOutcome<T> = try {
        block().fold<AuthOutcome<T>, T>(
            onSuccess = { AuthOutcome.Success(it) },
            onFailure = { AuthOutcome.Failure(mapAuthFailure(it), it.message) },
        )
    } catch (error: Throwable) {
        AuthOutcome.Failure(mapAuthFailure(error), error.message)
    }
}
