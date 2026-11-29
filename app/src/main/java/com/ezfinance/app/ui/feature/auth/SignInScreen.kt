package com.ezfinance.app.ui.feature.auth

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.AuthFailure
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField

@Composable
fun SignInScreen(viewModel: AuthViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val inlineError = if (state.failure == AuthFailure.INVALID_INPUT) "Enter a valid email and password" else null

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
        Text("Sign in to your unified finance account.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        EZField("Email", state.email, viewModel::onEmailChange, error = inlineError)
        EZField("Password", state.password, viewModel::onPasswordChange, error = inlineError)
        state.failure?.let { failure ->
            if (failure != AuthFailure.INVALID_INPUT) {
                Text(
                    authErrorMessage(failure),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        state.message?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
        EZButton("Sign in", viewModel::signIn, enabled = !state.isLoading)
        TextButton(onClick = { viewModel.navigate(AuthScreen.SIGN_UP) }, modifier = Modifier.fillMaxWidth()) {
            Text("Create an account")
        }
        TextButton(onClick = { viewModel.navigate(AuthScreen.FORGOT) }, modifier = Modifier.fillMaxWidth()) {
            Text("Forgot password?")
        }
    }
}



