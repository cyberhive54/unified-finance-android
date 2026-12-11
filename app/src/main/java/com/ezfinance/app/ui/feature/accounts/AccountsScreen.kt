package com.ezfinance.app.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import java.util.Locale

@Composable
private fun money(value: Double, currency: String): String =
    com.ezfinance.app.ui.common.money(currency, value, com.ezfinance.app.ui.common.LocalFormatPreferences.current)

@Composable
private fun AccountCard(account: Account) {
    EZCard {
        Text(account.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "${account.type.replace('_', ' ')} · ${account.currency}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            money(account.balance, account.currency),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun CreateAccountForm(state: AccountsUiState, viewModel: AccountsViewModel) {
    EZCard {
        Text("New account", style = MaterialTheme.typography.titleMedium)
        EZField("Name", state.name, viewModel::onNameChange, error = state.formError)
        EZField("Type (checking/savings/cash/credit/investment/other)", state.type, viewModel::onTypeChange)
        EZField("Currency (e.g. USD)", state.currency, viewModel::onCurrencyChange)
        EZField("Opening balance", state.opening, viewModel::onOpeningChange, error = state.formError)
        state.formError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
        }
        EZButton("Save account", viewModel::create, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeCreate, modifier = Modifier.fillMaxWidth()) {
            Text("Cancel")
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(viewModel: AccountsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState, fabLabel = "Add account", fabAction = { viewModel.openCreate() })

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.accounts.isEmpty() -> {
                Text("No accounts yet.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Add your first account", viewModel::openCreate)
            }
            else -> LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                items(state.accounts, key = { it.id }) { account -> AccountCard(account) }
            }
        }

    }
    if (state.showCreate) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = viewModel::closeCreate,
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth().padding(16.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                CreateAccountForm(state, viewModel)
            }
        }
    }
}
