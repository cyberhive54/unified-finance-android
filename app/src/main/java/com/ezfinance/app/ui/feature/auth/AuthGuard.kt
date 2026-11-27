package com.ezfinance.app.ui.feature.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.ui.common.EZSkeleton

/**
 * Single auth boundary: unauthenticated users only ever see auth screens,
 * a recovery session sees the reset form, everyone else sees the app content.
 * Navigation itself is owned by Task 5; this is the guard it will reuse.
 */
@Composable
fun AuthGuard(
    initialScreen: AuthScreen = AuthScreen.SIGN_IN,
    content: @Composable () -> Unit,
) {
    val repository = remember { SessionRepository() }
    val session by repository.sessionFlow.collectAsState(initial = null)
    val viewModel: AuthViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AuthViewModel(repository) as T
        },
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(initialScreen) {
        if (initialScreen != uiState.screen) viewModel.navigate(initialScreen)
    }

    when {
        session?.isRecovery == true -> ResetPasswordScreen(viewModel)
        session != null -> content()
        else -> when (uiState.screen) {
            AuthScreen.SIGN_IN -> SignInScreen(viewModel)
            AuthScreen.SIGN_UP -> SignUpScreen(viewModel)
            AuthScreen.FORGOT -> ForgotPasswordScreen(viewModel)
            AuthScreen.RESET -> ResetPasswordScreen(viewModel)
        }
    }
}

/** Exported for previews/tests that need a loading state without a live session. */
@Composable
fun AuthLoading(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    EZSkeleton(modifier, rows = 3)
}
