package com.ezfinance.app.ui.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.AuthFailure
import com.ezfinance.app.data.AuthOutcome
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.data.isValidEmail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthScreen { SIGN_IN, SIGN_UP, FORGOT, RESET }

/** Stable, user-facing copy; never surface SDK exception text. */
fun authErrorMessage(failure: AuthFailure): String = when (failure) {
    AuthFailure.NOT_CONFIGURED -> "Sign-in is not configured on this device. Contact support."
    AuthFailure.INVALID_INPUT -> "Check the fields and try again."
    AuthFailure.INVALID_CREDENTIALS -> "Email or password is incorrect."
    AuthFailure.EMAIL_IN_USE -> "An account with this email already exists."
    AuthFailure.WEAK_PASSWORD -> "Choose a longer password (at least 8 characters)."
    AuthFailure.NETWORK -> "Can't reach the server. Check your connection and try again."
    AuthFailure.UNKNOWN -> "Something went wrong. Try again."
}

data class AuthUiState(
    val screen: AuthScreen = AuthScreen.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val failure: AuthFailure? = null,
    val message: String? = null,
)

fun validateLogin(email: String, password: String): AuthFailure? = when {
    !isValidEmail(email) -> AuthFailure.INVALID_INPUT
    password.isBlank() -> AuthFailure.INVALID_INPUT
    else -> null
}

fun validateReset(newPassword: String, confirmPassword: String): AuthFailure? = when {
    newPassword.isBlank() -> AuthFailure.INVALID_INPUT
    newPassword != confirmPassword -> AuthFailure.INVALID_INPUT
    else -> null
}

/** Pure state transition, unit-tested without Android or network. */
fun applyOutcome(state: AuthUiState, outcome: AuthOutcome<*>, successMessage: String): AuthUiState = when (outcome) {
    is AuthOutcome.Success -> state.copy(
        isLoading = false,
        failure = null,
        message = successMessage,
    )
    is AuthOutcome.Failure -> state.copy(
        isLoading = false,
        failure = outcome.reason,
        message = outcome.detail,
    )
}

class AuthViewModel(private val repository: SessionRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun navigate(screen: AuthScreen) = _uiState.update {
        it.copy(screen = screen, failure = null, message = null)
    }

    fun onEmailChange(value: String) = _uiState.update { it.copy(email = value, failure = null) }

    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, failure = null) }

    fun onConfirmPasswordChange(value: String) = _uiState.update { it.copy(confirmPassword = value, failure = null) }

    fun signIn() {
        submit(validateLogin(_uiState.value.email, _uiState.value.password), "Signed in") {
            repository.signIn(_uiState.value.email, _uiState.value.password)
        }
    }

    fun signUp() {
        submit(validateLogin(_uiState.value.email, _uiState.value.password), "Account created") {
            repository.signUp(_uiState.value.email, _uiState.value.password)
        }
    }

    fun requestReset() {
        submit(
            if (isValidEmail(_uiState.value.email)) null else AuthFailure.INVALID_INPUT,
            "Reset link sent",
        ) {
            repository.sendPasswordReset(_uiState.value.email)
        }
    }

    fun resetPassword() {
        submit(
            validateReset(_uiState.value.password, _uiState.value.confirmPassword),
            "Password updated",
        ) {
            repository.updatePassword(_uiState.value.password)
        }
    }

    private fun submit(
        validationError: AuthFailure?,
        successMessage: String,
        call: suspend () -> AuthOutcome<*>,
    ) {
        if (validationError != null) {
            _uiState.update { it.copy(isLoading = false, failure = validationError, message = null) }
            return
        }
        _uiState.update { it.copy(isLoading = true, failure = null, message = null) }
        viewModelScope.launch {
            _uiState.update { applyOutcome(it, call(), successMessage) }
        }
    }
}
