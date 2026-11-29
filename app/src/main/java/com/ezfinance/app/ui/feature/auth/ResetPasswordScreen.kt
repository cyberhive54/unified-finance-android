package com.ezfinance.app.ui.feature.auth

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.AuthFailure
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField

/** Shown when the ezfinance://auth/reset deep link produced a recovery session. */
@Composable
fun ResetPasswordScreen(viewModel: AuthViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val inlineError = if (state.failure == AuthFailure.INVALID_INPUT) "Passwords must match and not be empty" else null

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Choose a new password", style = MaterialTheme.typography.headlineMedium)
        Text("The recovery link has been verified. Enter a new password below.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        EZField("New password", state.password, viewModel::onPasswordChange, error = inlineError)
        EZField("Confirm password", state.confirmPassword, viewModel::onConfirmPasswordChange, error = inlineError)
        state.message?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
        state.failure?.let { failure ->
            if (failure != AuthFailure.INVALID_INPUT) {
                Text(
                    authErrorMessage(failure),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        EZButton("Update password", viewModel::resetPassword, enabled = !state.isLoading)
    }
}



