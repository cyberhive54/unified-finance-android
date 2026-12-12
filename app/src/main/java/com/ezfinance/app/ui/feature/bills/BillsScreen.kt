package com.ezfinance.app.ui.feature.bills

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

@Composable
private fun RemoteImage(url: String, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    var bitmap by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    LaunchedEffect(url, attempt) {
        loading = true
        bitmap = if (safeViewerUrl(url)) {
            withContext(Dispatchers.IO) {
                runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()
            }
        } else null
        loading = false
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val image = bitmap
        when {
            loading -> Text("Loading bill image…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            image != null -> Image(
                image.asImageBitmap(),
                contentDescription = "Bill image",
                modifier = Modifier.fillMaxSize(),
                contentScale = scale,
            )
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Bill image unavailable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { attempt += 1 }) { Text("Retry") }
            }
        }
    }
}

@Composable
private fun BillRowCard(row: BillRow, contactName: String, onView: () -> Unit, onDelete: () -> Unit) {
    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(row.imageUrl, Modifier.size(56.dp))
            Spacer(Modifier.size(12.dp))
            val amount = row.billAmount?.let { com.ezfinance.app.ui.common.formatAmount(it, com.ezfinance.app.ui.common.LocalFormatPreferences.current) }
            val copy = billRow(row.billNumber, com.ezfinance.app.ui.common.formatDateIso(row.billDate, com.ezfinance.app.ui.common.LocalFormatPreferences.current), amount, contactName)
            Column(Modifier.weight(1f)) {
                Text(copy.first, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(copy.second, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onView, modifier = Modifier.heightIn(min = 48.dp)) { Text("View") }
            TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete") }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun BillForm(state: BillsUiState, viewModel: BillsViewModel) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (bytes != null) viewModel.uploadImage(bytes, mime)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Add bill", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { picker.launch("image/*") }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Choose bill image")
        }
        if (state.imageUrl.isNotBlank()) {
            Text("Image ready", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        EZField("Bill number", state.billNumber, viewModel::onBillNumber)
        EZField("Bill date (YYYY-MM-DD)", state.billDate, viewModel::onBillDate, error = state.formError)
        EZField("Amount", state.amount, viewModel::onAmount, error = state.formError)
        EZField("Contact ID (optional)", state.contactId, viewModel::onContactId)
        EZField("Ledger entry ID (optional)", state.ledgerEntryId, viewModel::onLedgerEntryId)
        EZField("Notes (optional)", state.notes, viewModel::onNotes)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(if (state.isSaving) "Saving…" else "Save bill", viewModel::create, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun BillViewer(bill: BillRow, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Bill ${bill.billNumber ?: "—"}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        if (safeViewerUrl(bill.imageUrl)) {
            RemoteImage(bill.imageUrl, Modifier.fillMaxWidth().height(240.dp), ContentScale.Fit)
        } else {
            Text("Unsafe image URL — not displayed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Text("Date ${com.ezfinance.app.ui.common.formatDateIso(bill.billDate, com.ezfinance.app.ui.common.LocalFormatPreferences.current)}", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Amount ${bill.billAmount?.let { com.ezfinance.app.ui.common.formatAmount(it, com.ezfinance.app.ui.common.LocalFormatPreferences.current) } ?: "—"}",
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
    }
}

@Composable
private fun BillDelete(id: String, state: BillsUiState, viewModel: BillsViewModel) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Delete bill?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "The bill is hidden from the list. Its attachment record is retained for audit; no image is deleted.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        EZField("Reason (optional)", state.reason, viewModel::onReason)
        EZButton(if (state.isSaving) "Deleting…" else "Delete bill", { viewModel.delete(id, state.reason) }, enabled = !state.isSaving)
        TextButton(onClick = viewModel::closeDrawer, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun BillDrawerSheet(state: BillsUiState, viewModel: BillsViewModel) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (val drawer = state.drawer) {
                BillDrawer.Form -> BillForm(state, viewModel)
                is BillDrawer.View -> {
                    val bill = state.bills.firstOrNull { it.id == drawer.id }
                    if (bill != null) BillViewer(bill, viewModel::closeDrawer)
                }
                is BillDrawer.Delete -> BillDelete(drawer.id, state, viewModel)
                BillDrawer.None -> Unit
            }
        }
    }
}

@Composable
fun BillsScreen(
    viewModel: BillsViewModel,
    modifier: Modifier = Modifier,
    pendingBill: com.ezfinance.app.data.repository.CapturedItem? = null,
    onPendingBillConsumed: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(pendingBill) {
        if (pendingBill != null) {
            val bytes = pendingBill.fields.originalPath?.let { path ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { java.io.File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()
                }
            }
            viewModel.openPrefilled(
                amount = pendingBill.fields.amount?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() } ?: "",
                date = pendingBill.fields.dateStr ?: pendingBill.row.capturedAt.take(10),
                notes = pendingBill.fields.merchant.orEmpty(),
                imageBytes = bytes,
                mime = "image/jpeg",
            )
            onPendingBillConsumed()
        }
    }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState, fabLabel = "Add bill", fabAction = { viewModel.openCreate() })

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.bills.isEmpty() -> {
                Text("No bills yet. Add a bill image to attach it to your ledger.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Add a bill", viewModel::openCreate)
            }
            else -> LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                items(state.bills, key = { it.id }) { bill ->
                    BillRowCard(
                        bill,
                        bill.contactId?.let { state.contactNames[it] } ?: "—",
                        { viewModel.openView(bill.id) },
                        { viewModel.openDelete(bill.id) },
                    )
                }
            }
        }
    }

    if (state.drawer != BillDrawer.None) BillDrawerSheet(state, viewModel)
}
