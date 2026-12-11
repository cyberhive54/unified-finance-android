package com.ezfinance.app.ui.feature.contacts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.GlassPill
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.ScoredContact
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.TrendBars
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.LocalAppColors

@Composable
private fun HighlightedName(name: String, query: String) {
    val spans = highlightSegments(name, query)
    val annotated = buildAnnotatedString {
        spans.forEach { (text, matched) ->
            if (matched) withStyle(SpanStyle(color = LocalAppColors.current.accent)) { append(text) }
            else append(text)
        }
    }
    Text(annotated, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Avatar(name: String, color: Color) {
    Box(
        Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            avatarInitial(name),
            style = MaterialTheme.typography.titleMedium,
            color = color,
        )
    }
}

@Composable
private fun KpiBand(state: ContactsUiState) {
    val contacts = state.snapshot?.contacts.orEmpty()
    val owed = LinkedHashMap<String, Double>()
    val owe = LinkedHashMap<String, Double>()
    contacts.forEach { summary ->
        if (summary.balance > 0) owed[summary.currency] = (owed[summary.currency] ?: 0.0) + summary.balance
        else if (summary.balance < 0) owe[summary.currency] = (owe[summary.currency] ?: 0.0) - summary.balance
    }
    val net = LinkedHashMap<String, Double>()
    (owed.keys + owe.keys).distinct().forEach { currency ->
        net[currency] = (owed[currency] ?: 0.0) - (owe[currency] ?: 0.0)
    }
    EZCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Contacts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(contacts.size.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("You are owed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(owed), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("You owe", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(owe), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("Net", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(net), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun SortControl(state: ContactsUiState, viewModel: ContactsViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(sortDisplayLabel(state.sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ContactSort.entries.forEach { sort ->
                DropdownMenuItem(text = { Text(sortDisplayLabel(sort.key)) }, onClick = {
                    viewModel.selectSort(sort.key)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun ContactForm(state: ContactsUiState, viewModel: ContactsViewModel) {
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (bytes != null) viewModel.uploadPhoto(bytes, mime)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(
            if ((state.drawer as? ContactDrawer.Form)?.id == null) "New contact" else "Edit contact",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Name", state.name, viewModel::onName, error = state.formError)
        EZSegmentedSelector(
            options = listOf("customer" to "Customer", "supplier" to "Supplier", "other" to "Other"),
            selected = listOf("customer" to "Customer", "supplier" to "Supplier", "other" to "Other")
                .firstOrNull { it.first == state.type } ?: ("customer" to "Customer"),
            onSelect = { viewModel.onType(it.first) },
            label = { it.second },
        )
        EZField("Phone", state.phone, viewModel::onPhone)
        EZField("Email", state.email, viewModel::onEmail)
        EZField("Address", state.address, viewModel::onAddress)
        EZField("Notes", state.notes, viewModel::onNotes)
        EZField("Photo URL (signed upload)", state.photoUrl, viewModel::onPhotoUrl)
        TextButton(onClick = { photoPicker.launch("image/*") }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Choose photo (signed upload)")
        }
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(if (state.isSaving) "Saving…" else "Save contact", viewModel::save, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun ContactDetail(state: ContactsUiState, id: String, viewModel: ContactsViewModel) {
    var showTrendTable by remember { mutableStateOf(false) }
    val summary = state.snapshot?.contacts?.firstOrNull { it.contact.id == id }
    val contact = summary?.contact
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (contact == null) {
            Text("Contact not found.", style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(contact.name, LocalAppColors.current.accent)
            Spacer(Modifier.size(8.dp))
            Text(contact.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(contact.type, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        summary.activity.let { stats ->
            Text("Balance ${money(summary.currency, summary.balance)}", style = MaterialTheme.typography.bodyMedium)
            Text("${stats.count} entries · last ${stats.lastDate.ifBlank { "—" }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text("Six-month trend", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        GlassPill(
            text = if (showTrendTable) "Show chart" else "Show data table",
            selected = showTrendTable,
            onClick = { showTrendTable = !showTrendTable },
        )
        val trend = contactTrend(state.entries, id, state.today)
        if (showTrendTable) {
            trend.forEach { point ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(point.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "in ${money("USD", point.income)} · out ${money("USD", point.expenses)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        } else {
            TrendBars(trend)
        }
        TextButton(onClick = { viewModel.openEdit(id) }, modifier = Modifier.fillMaxWidth()) { Text("Edit") }
        TextButton(onClick = { viewModel.openDelete(id) }, modifier = Modifier.fillMaxWidth()) { Text("Delete") }
    }
}

@Composable
private fun ContactDelete(id: String, state: ContactsUiState, viewModel: ContactsViewModel) {
    val linked = state.snapshot?.contacts?.firstOrNull { it.contact.id == id }?.activity?.count ?: 0
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Delete contact?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "$linked linked ledger ${if (linked == 1) "entry keeps" else "entries keep"} its amount and date but lose this contact link. Balances are recalculated from the remaining entries.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Reason (optional)", state.reason, viewModel::onReason)
        EZButton(if (state.isSaving) "Deleting…" else "Soft delete", { viewModel.delete(id, state.reason) }, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun ContactDrawerSheet(state: ContactsUiState, viewModel: ContactsViewModel) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (val drawer = state.drawer) {
                is ContactDrawer.Form -> ContactForm(state, viewModel)
                is ContactDrawer.Detail -> ContactDetail(state, drawer.id, viewModel)
                is ContactDrawer.Delete -> ContactDelete(drawer.id, state, viewModel)
                ContactDrawer.None -> Unit
            }
        }
    }
}

@Composable
fun ContactsScreen(viewModel: ContactsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    val results = remember(state.snapshot, state.query, state.sort) { viewModel.visibleContacts() }

    val listState = rememberLazyListState()
    RegisterScrollChrome(listState, fabLabel = "Add contact", fabAction = { viewModel.openCreate() })

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EZField("Search", state.query, viewModel::onQuery)
        EZSegmentedSelector(
            options = ContactView.entries,
            selected = ContactView.entries.firstOrNull { it.key == state.view } ?: ContactView.CARD,
            onSelect = { viewModel.selectView(it.key) },
            label = { viewLabel(it.key) },
        )
        SortControl(state, viewModel)

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("Contacts could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            results.isEmpty() -> {
                Text("No contacts match this search.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Add a contact", viewModel::openCreate)
            }
            else -> {
                KpiBand(state)
                when (state.view) {
                    ContactView.GRID.key -> LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                        items(results, key = { it.contact.id }) { scored ->
                            Pressable(onClick = { viewModel.openDetail(scored.contact.id) }) {
                                EZCard {
                                    HighlightedName(scored.contact.name, state.query)
                                    Text(avatarInitial(scored.contact.name), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    ContactView.LIST.key -> LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                        items(results, key = { it.contact.id }) { scored ->
                            Pressable(onClick = { viewModel.openDetail(scored.contact.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                HighlightedName(scored.contact.name, state.query)
                            }
                        }
                    }
                    else -> LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                        items(results, key = { it.contact.id }) { scored ->
                            Pressable(onClick = { viewModel.openDetail(scored.contact.id) }) {
                                EZCard {
                                    Avatar(scored.contact.name, LocalAppColors.current.accent)
                                    HighlightedName(scored.contact.name, state.query)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }

    if (state.drawer != ContactDrawer.None) ContactDrawerSheet(state, viewModel)
}

