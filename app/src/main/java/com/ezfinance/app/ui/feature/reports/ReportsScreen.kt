package com.ezfinance.app.ui.feature.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.Routes

@Composable
private fun RowScope.PresetPicker(state: ReportsUiState, viewModel: ReportsViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.weight(1f)) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(presetLabel(state.preset))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DatePreset.entries.forEach { preset ->
                DropdownMenuItem(
                    text = { Text(presetLabel(preset)) },
                    onClick = { viewModel.selectPreset(preset); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun RowScope.CurrencyPicker(state: ReportsUiState, viewModel: ReportsViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val currencies = listOf("USD", "EUR", "GBP", "INR")
    Box(Modifier.weight(1f)) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(state.displayCurrency)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            currencies.forEach { currency ->
                DropdownMenuItem(
                    text = { Text(currency) },
                    onClick = { viewModel.selectCurrency(currency); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Text(
        "$label: $value",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun ExportPanel(onClose: () -> Unit, onImport: () -> Unit, onExport: () -> Unit, message: String?) {
    EZCard {
        Text("Export", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Export writes personal.csv, ledger.csv, groups.csv and snapshot.json from this unified view. " +
                "Import uses one wizard for personal finance and ledger rows.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Export ZIP") }
        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text("Import CSV") }
        message?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun ExportSheet(
    state: ReportsUiState,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            ExportPanel(onDismiss, onImport, onExport, state.exportMessage)
        }
    }
}

@Composable
private fun SummaryBand(state: ReportsUiState) {
    val summary = reportSummary(state.tab, state.snapshot)
    if (summary.isEmpty()) return
    EZCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            summary.forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun UnconvertedBanner(count: Int) {
    val message = unconvertedMessage(count) ?: return
    EZCard {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Values without a stored rate are shown as Unconverted instead of a guessed 1:1 rate.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CombinedRows(state: ReportsUiState, onNavigate: (String) -> Unit) {
    val snapshot = state.snapshot ?: return
    snapshot.combined.forEach { row ->
        EZCard {
            Text(row.module, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Field("Records", row.records.toString())
            Field("Detail", row.detail)
            Field("Net / total (${state.displayCurrency})", reportMoney(row.total, state.displayCurrency))
            TextButton(onClick = { onNavigate(row.href) }) { Text(row.linkLabel) }
        }
        Spacer(Modifier.height(8.dp))
    }
    Text(
        "Totals stay per module; income, money owed and shared expenses are never added together.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportZip { bytes ->
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            viewModel.exportSaved()
        }
    }
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                "Reports",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::toggleExport) { Text("Export") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetPicker(state, viewModel)
            CurrencyPicker(state, viewModel)
        }
        if (state.preset == DatePreset.CUSTOM) {
            EZField("From (YYYY-MM-DD)", state.customFrom, viewModel::onCustomFrom)
            EZField("To (YYYY-MM-DD)", state.customTo, viewModel::onCustomTo)
            if (state.customFrom.isNotBlank() != state.customTo.isNotBlank()) {
                Text(
                    "Enter both dates to apply a custom range.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = viewModel::load, modifier = Modifier.fillMaxWidth()) { Text("Apply range") }
        }

        ScrollableTabRow(selectedTabIndex = ReportTabs.ALL.indexOf(state.tab).coerceAtLeast(0)) {
            ReportTabs.ALL.forEach { tab ->
                Tab(
                    selected = state.tab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    text = { Text(tabLabel(tab)) },
                )
            }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("Reports could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                SummaryBand(state)
                if (state.snapshot!!.unconverted > 0) UnconvertedBanner(state.snapshot!!.unconverted)
                LazyColumn(Modifier.fillMaxSize().weight(1f)) {
                    when (state.tab) {
                        ReportTabs.COMBINED -> item { CombinedRows(state, onNavigate) }
                        ReportTabs.PERSONAL -> items(state.snapshot!!.personal.items, key = { it.row.id }) { item ->
                            EZCard {
                                Field("Date", item.row.date)
                                Field("Description", item.row.description)
                                Field("Category", item.row.category)
                                Field("Type", item.row.type)
                                Field("Original", money(item.row.currency, item.original))
                                Field("Display (${state.displayCurrency})", reportMoney(item.amount, state.displayCurrency))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        ReportTabs.LEDGER -> items(state.snapshot!!.ledger.items, key = { it.row.id }) { item ->
                            EZCard {
                                Field("Date", item.row.date)
                                Field("Contact", item.row.contact)
                                Field("Type", item.row.typeLabel)
                                Field("Description", item.row.description)
                                Field("Original", money(item.row.currency, item.original))
                                Field("Display (${state.displayCurrency})", reportMoney(item.amount, state.displayCurrency))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        ReportTabs.GROUPS -> items(state.snapshot!!.groups.items, key = { it.row.id }) { item ->
                            EZCard {
                                Field("Group", item.row.groupName)
                                Field("Date", item.row.date)
                                Field("Expense", item.row.expense)
                                Field("Split rule", item.row.splitRule)
                                Field("Original", money(item.row.currency, item.original))
                                Field("Display (${state.displayCurrency})", reportMoney(item.amount, state.displayCurrency))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

    }
    if (state.showExport) {
        ExportSheet(
            state = state,
            onDismiss = viewModel::toggleExport,
            onImport = { onNavigate(Routes.IMPORT) },
            onExport = { exportLauncher.launch("ezfinance-export.zip") },
        )
    }
}
