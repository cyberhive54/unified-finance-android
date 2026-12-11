package com.ezfinance.app.ui.feature.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.AlertIcon
import com.ezfinance.app.ui.common.DownloadIcon
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.resolveDateRange
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import java.time.LocalDate

/**
 * Reports (step 36 redesign): picker boxes + range caption + Import on the
 * caption row, Export pill in the picker row, badged tabs, per-tab money
 * strip, slim unconverted strip, compact tappable rows, glass export sheet
 * with preparing/success states. Controls stay visible while loading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    onNavigate: (String) -> Unit,
    onOpenTransaction: (String) -> Unit = {},
    onOpenGroup: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportZip { bytes ->
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            viewModel.exportSaved()
        }
    }
    LaunchedEffect(Unit) { viewModel.load() }

    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var presetOpen by remember { mutableStateOf(false) }
    var currencyOpen by remember { mutableStateOf(false) }
    val snapshot = state.snapshot

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PickerBox(
                label = presetLabel(state.preset),
                expanded = presetOpen,
                onExpandedChange = { presetOpen = it },
                options = DatePreset.entries.map { presetLabel(it) },
                selected = presetLabel(state.preset),
                onSelect = { label ->
                    viewModel.selectPreset(DatePreset.entries.first { presetLabel(it) == label })
                },
                modifier = Modifier.weight(1f),
            )
            PickerBox(
                label = state.displayCurrency,
                expanded = currencyOpen,
                onExpandedChange = { currencyOpen = it },
                options = listOf("USD", "EUR", "GBP", "INR"),
                selected = state.displayCurrency,
                onSelect = { viewModel.selectCurrency(it) },
                modifier = Modifier.width(104.dp),
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .clickable { viewModel.toggleExport() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text("Export", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = LocalAppColors.current.accentStrong)
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                rangeCaption(state, snapshot, prefs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onNavigate(Routes.IMPORT) }) {
                Icon(DownloadIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import")
            }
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

        EZPillRow(
            options = ReportTabs.ALL,
            selected = state.tab,
            onSelect = viewModel::selectTab,
            label = { tabLabel(it) },
            badgeFor = { tab ->
                val snap = state.snapshot ?: return@EZPillRow null
                when (tab) {
                    ReportTabs.COMBINED -> snap.combined.sumOf { it.records }
                    else -> snap.combined.firstOrNull { it.key == tab }?.records
                }
            },
        )

        when {
            state.isLoading && snapshot == null -> ReportsSkeleton()
            state.error != null && snapshot == null ->
                EZErrorState(message = state.error!!, onRetry = viewModel::load)
            snapshot == null -> {
                Text("Reports could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                LazyColumn(
                    Modifier.fillMaxSize().weight(1f),
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp),
                ) {
                    if (state.isStale || state.isRefreshing) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when {
                                        state.isRefreshing -> "Refreshing…"
                                        state.refreshFailed -> "Couldn't refresh · showing cached data${state.updatedLabel?.let { " from $it" } ?: ""}"
                                        else -> "Showing cached data · updated ${state.updatedLabel ?: ""}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = viewModel::refresh, enabled = !state.isRefreshing) { Text("Refresh") }
                            }
                        }
                    }
                    item { SummaryStripCard(state, snapshot, prefs) }
                    if (snapshot.unconverted > 0) {
                        item {
                            AmberStrip(
                                message = unconvertedMessage(snapshot.unconverted) ?: "",
                                onClick = { onNavigate(Routes.SETTINGS_EXCHANGE) },
                            )
                        }
                    }
                    when (state.tab) {
                        ReportTabs.COMBINED -> item {
                            CombinedRows(snapshot, prefs) { tab -> viewModel.selectTab(tab) }
                        }
                        ReportTabs.PERSONAL -> {
                            if (snapshot.personal.items.isEmpty()) {
                                item { Text("No rows in this range.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(4.dp)) }
                            } else {
                                items(snapshot.personal.items, key = { it.row.id }) { item ->
                                    PersonalRow(item, snapshot.displayCurrency, prefs) { onOpenTransaction(item.row.id) }
                                }
                            }
                        }
                        ReportTabs.LEDGER -> {
                            if (snapshot.ledger.items.isEmpty()) {
                                item { Text("No rows in this range.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(4.dp)) }
                            } else {
                                items(snapshot.ledger.items, key = { it.row.id }) { item ->
                                    LedgerRow(item, snapshot.displayCurrency, prefs) { onNavigate(Routes.LEDGER) }
                                }
                            }
                        }
                        else -> {
                            if (snapshot.groups.items.isEmpty()) {
                                item { Text("No rows in this range.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(4.dp)) }
                            } else {
                                items(snapshot.groups.items, key = { it.row.id }) { item ->
                                    GroupRow(item, snapshot.displayCurrency, prefs) {
                                        if (item.row.groupId.isNotBlank()) onOpenGroup(item.row.groupId)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showExport) {
        ExportSheet(
            state = state,
            snapshot = snapshot,
            onDismiss = viewModel::toggleExport,
            onExportClick = { exportLauncher.launch("ezfinance-export.zip") },
        )
    }
}

private fun rangeCaption(state: ReportsUiState, snapshot: ReportsSnapshot?, prefs: FormatPreferences): String {
    val todayStr = LocalDate.now().toString()
    val range = resolveDateRange(
        state.preset,
        todayStr,
        state.customFrom.takeIf { it.isNotBlank() },
        state.customTo.takeIf { it.isNotBlank() },
    )
    val base = when (range) {
        is FilterRange.Range -> "${formatDateIso(range.range.from, prefs)} – ${formatDateIso(range.range.to, prefs)}"
        else -> if (state.preset == DatePreset.ALL) "All dates" else "Custom range"
    }
    val records = snapshot?.combined?.sumOf { it.records }
    return if (records != null) "$base · $records records" else base
}

@Composable
private fun PickerBox(
    label: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .clickable { onExpandedChange(true) }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                fontSize = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    trailingIcon = if (option == selected) {
                        { Text("✓", color = LocalAppColors.current.accentStrong, fontWeight = FontWeight.Bold) }
                    } else {
                        null
                    },
                    onClick = {
                        onExpandedChange(false)
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun SummaryStripCard(state: ReportsUiState, snapshot: ReportsSnapshot, prefs: FormatPreferences) {
    val entries: List<Triple<String, String, Boolean>> = if (state.tab == ReportTabs.COMBINED) {
        reportSummary(state.tab, snapshot).map { (label, value) -> Triple(label, value, false) }
    } else {
        reportStripValues(state.tab, snapshot).map { entry ->
            when {
                entry.count != null -> Triple(entry.label, entry.count.toString(), false)
                entry.amount == null -> Triple(entry.label, "Unconverted", true)
                else -> Triple(entry.label, money(snapshot.displayCurrency, entry.amount, prefs), false)
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { (label, value, isUnconverted) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        value,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isUnconverted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AmberStrip(message: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AlertIcon, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(message, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Tap to fix rates", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && it.first().isLetterOrDigit() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

@Composable
private fun AmountStack(originalText: String, originalColor: androidx.compose.ui.graphics.Color, convertedText: String, unconverted: Boolean) {
    Column(horizontalAlignment = Alignment.End) {
        Text(originalText, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = originalColor, maxLines = 1)
        Text(
            convertedText,
            fontSize = 11.5.sp,
            color = if (unconverted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (unconverted) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun Tile(initials: String) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PersonalRow(item: ConvertedRow<PersonalReportRow>, displayCurrency: String, prefs: FormatPreferences, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val income = item.row.type == "Income"
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tile(initialsOf(item.row.description))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.row.description, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${item.row.category} · ${formatDateIso(item.row.date, prefs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        AmountStack(
            originalText = (if (income) "+" else "−") + money(item.currency, item.original, prefs),
            originalColor = if (income) colors.success else MaterialTheme.colorScheme.error,
            convertedText = item.amount?.let { money(displayCurrency, it, prefs) } ?: "Unconverted",
            unconverted = item.amount == null,
        )
    }
}

@Composable
private fun LedgerRow(item: ConvertedRow<LedgerReportRow>, displayCurrency: String, prefs: FormatPreferences, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val gave = item.row.typeLabel == "You Gave"
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tile(initialsOf(item.row.contact))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.row.contact, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${item.row.typeLabel} · ${formatDateIso(item.row.date, prefs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        AmountStack(
            originalText = (if (gave) "+" else "−") + money(item.currency, item.original, prefs),
            originalColor = if (gave) colors.success else MaterialTheme.colorScheme.error,
            convertedText = item.amount?.let { money(displayCurrency, it, prefs) } ?: "Unconverted",
            unconverted = item.amount == null,
        )
    }
}

@Composable
private fun GroupRow(item: ConvertedRow<GroupsReportRow>, displayCurrency: String, prefs: FormatPreferences, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tile(initialsOf(item.row.groupName))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.row.expense, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${item.row.groupName} · ${formatDateIso(item.row.date, prefs)} · ${item.row.splitRule}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        AmountStack(
            originalText = money(item.currency, item.original, prefs),
            originalColor = MaterialTheme.colorScheme.onSurface,
            convertedText = item.amount?.let { money(displayCurrency, it, prefs) } ?: "Unconverted",
            unconverted = item.amount == null,
        )
    }
}

@Composable
private fun CombinedRows(snapshot: ReportsSnapshot, prefs: FormatPreferences, onSelectTab: (String) -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column {
            snapshot.combined.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable { onSelectTab(row.key) }.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Tile(initialsOf(row.module))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.module, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(row.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        if (row.total == null) {
                            Text("Unconverted", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error, maxLines = 1)
                        } else {
                            Text(
                                money(snapshot.displayCurrency, row.total, prefs),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                        Text("${row.records} records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    Text(
        "Totals stay per module; income, money owed and shared expenses are never added together.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(
    state: ReportsUiState,
    snapshot: ReportsSnapshot?,
    onDismiss: () -> Unit,
    onExportClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val success = state.exportMessage == "ZIP saved"
    val files = listOf(
        "personal.csv" to "${snapshot?.personal?.items?.size ?: 0} rows",
        "ledger.csv" to "${snapshot?.ledger?.items?.size ?: 0} rows",
        "groups.csv" to "${snapshot?.groups?.items?.size ?: 0} rows",
        "snapshot.json" to "settings + rates",
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp).padding(bottom = 22.dp)) {
            if (success) {
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(colors.success.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(28.dp))
                    }
                    Text("ZIP saved", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 14.dp))
                    Text(
                        "Your ${presetLabel(state.preset)} · ${state.displayCurrency} archive is ready.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                    )
                }
                files.forEach { (name, sub) ->
                    FileRow(name, sub, checked = true)
                }
                EZButton("Done", onDismiss, modifier = Modifier.padding(top = 16.dp))
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("Export your data", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "A ZIP archive of ${presetLabel(state.preset)} · ${state.displayCurrency} — personal, ledger and group records as CSV, plus a JSON snapshot.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }
                Column(Modifier.padding(top = 14.dp)) {
                    files.forEach { (name, sub) -> FileRow(name, sub, checked = false) }
                }
                if (state.isExporting) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                if (!state.exportMessage.isNullOrBlank()) {
                    Text(
                        state.exportMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                EZButton(
                    if (state.isExporting) "Preparing ZIP…" else "Export ZIP",
                    onExportClick,
                    enabled = !state.isExporting,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun FileRow(name: String, sub: String, checked: Boolean) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (name.endsWith(".csv")) "CSV" else "JSON", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.accentStrong)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 13.5.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
        }
    }
}

/** Layout-shaped cold-start skeleton (controls stay real above it). */
@Composable
private fun ReportsSkeleton() {
    val colors = LocalAppColors.current
    fun sk(modifier: Modifier = Modifier) = modifier.background(colors.shimmerBase).shimmer()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f)) {
                        Box(sk(Modifier.width(56.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                        Spacer(Modifier.height(8.dp))
                        Box(sk(Modifier.width(76.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
                    }
                }
            }
        }
        Box(sk(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))))
        repeat(3) {
            Box(
                Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp))
                    .background(colors.shimmerBase)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            )
        }
    }
}
