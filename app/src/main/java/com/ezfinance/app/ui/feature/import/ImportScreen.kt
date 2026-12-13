package com.ezfinance.app.ui.feature.import

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import android.provider.OpenableColumns
import java.io.InputStream
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZField

private val STEPS = listOf("Upload file", "Map headers", "Review & correct")
private val PERSONAL_FIELDS = listOf("date", "type", "amount", "description", "account_id", "category", "notes")
private val LEDGER_FIELDS = listOf("contact_name", "date", "you_give", "you_got", "description", "notes")
private const val MAX_CSV_BYTES = 5L * 1024 * 1024

private fun readBounded(stream: InputStream): String {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > MAX_CSV_BYTES) error("CSV is larger than 5 MB")
        out.write(buffer, 0, read)
    }
    return out.toString(Charsets.UTF_8.name())
}

@Composable
private fun StepIndicator(state: ImportScreenState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        STEPS.forEachIndexed { index, label ->
            Text(
                "${index + 1}. $label${if (state.step == index + 1) " •" else ""}",
                style = MaterialTheme.typography.labelMedium,
                color = if (state.step == index + 1) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourcePicker(state: ImportScreenState, viewModel: ImportViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("personal" to "Personal finance", "ledger" to "Ledger", "groups" to "Groups (later)").forEach { (key, label) ->
            TextButton(
                onClick = { if (key != "groups") viewModel.switchSource(key) },
                enabled = key != "groups",
            ) { Text(if (state.source == key) "$label •" else label) }
        }
    }
}

@Composable
private fun UploadStep(viewModel: ImportViewModel) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var name = "import.csv"
        var size = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0) ?: name
                    size = cursor.getLong(1)
                }
            }
        if (size > MAX_CSV_BYTES) {
            viewModel.onFileError("CSV file is too large (5 MB maximum)")
            return@rememberLauncherForActivityResult
        }
        val text = try {
            context.contentResolver.openInputStream(uri)?.use { readBounded(it) }
        } catch (error: IllegalStateException) {
            viewModel.onFileError(error.message ?: "CSV could not be read")
            null
        }
        if (text != null) viewModel.onCsv(text, name, if (size >= 0) size else text.toByteArray().size.toLong())
    }
    EZCard {
        Text("Choose a CSV file", style = MaterialTheme.typography.titleMedium)
        Text("Maximum 5 MB and 500 rows. Columns are mapped in the next step.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { picker.launch(arrayOf("text/csv", "text/*", "application/*")) }) { Text("Choose file") }
    }
}

@Composable
private fun MappingStep(state: ImportScreenState, viewModel: ImportViewModel) {
    val fields = if (state.source == "ledger") LEDGER_FIELDS else PERSONAL_FIELDS
    val headers = state.csv?.headers.orEmpty()
    Text("Date order", style = MaterialTheme.typography.titleSmall)
    EZPillRow(
        options = listOf(false, true),
        selected = state.monthFirstDates,
        onSelect = viewModel::onDateOrder,
        label = { monthFirst -> if (monthFirst) "MM/DD" else "DD/MM" },
    )
    Spacer(Modifier.height(8.dp))
    fields.forEach { field ->
        var expanded by remember { mutableStateOf(false) }
        val current = state.mapping[field]
        Box(Modifier.fillMaxWidth()) {
            TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text("$field → ${current?.let { headers.getOrNull(it) } ?: "skip"}")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("skip") }, onClick = {
                    viewModel.onMapping(field, -1)
                    expanded = false
                })
                headers.forEachIndexed { index, header ->
                    DropdownMenuItem(text = { Text(header) }, onClick = {
                        viewModel.onMapping(field, index)
                        expanded = false
                    })
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ReviewStep(state: ImportScreenState, viewModel: ImportViewModel) {
    val csv = state.csv ?: return
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    EZField(
        if (state.source == "ledger") "Existing contact name" else "Destination account ID",
        state.accountId,
        viewModel::onAccountId,
    )
    LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
        itemsIndexed(csv.rows) { index, row ->
            EZCard {
                Row(Modifier.fillMaxWidth()) {
                    Checkbox(checked = index in state.selected, onCheckedChange = { viewModel.toggleRow(index) })
                    Text(
                        row.values.take(4).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun ImportScreen(viewModel: ImportViewModel, onViewTransactions: () -> Unit = {}, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val sound = rememberFeedbackSound()
    LaunchedEffect(state.message, state.error) {
        if (state.error != null) sound(FeedbackSound.Error)
        if (state.message != null) sound(FeedbackSound.Success)
    }
    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SourcePicker(state, viewModel)
        StepIndicator(state)

        when (state.step) {
            1 -> UploadStep(viewModel)
            2 -> MappingStep(state, viewModel)
            3 -> ReviewStep(state, viewModel)
        }
        state.error?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) }
        state.message?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.step > 1) TextButton(onClick = viewModel::previousStep) { Text("Back") }
            if (state.step < 3) {
                EZButton("Next", viewModel::nextStep)
            } else {
                EZButton(if (state.isImporting) "Importing…" else "Import selected", viewModel::import, enabled = !state.isImporting)
            }
        }
    }

    if (state.isImporting) {
        ImportProgressDialog(state = state, onCancel = viewModel::cancelImport)
    }
    val created = state.importCreated
    if (created != null) {
        ImportSuccessDialog(
            state = state,
            created = created,
            onViewTransactions = {
                viewModel.dismissImportSuccess()
                onViewTransactions()
            },
            onDone = viewModel::dismissImportSuccess,
        )
    }
}

@Composable
private fun GlassDialogCard(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .width(320.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .padding(24.dp),
        ) {
            Column(content = { content() })
        }
    }
}

@Composable
private fun ImportProgressDialog(state: ImportScreenState, onCancel: () -> Unit) {
    val total = state.importTotal.coerceAtLeast(1)
    val fraction = (state.importDone.toFloat() / total).coerceIn(0f, 1f)
    GlassDialogCard(onDismiss = {}) {
        Text(
            "Importing ${state.fileName ?: "import.csv"}",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "Rows are inserted into ${if (state.source == "ledger") "Ledger" else "Personal finance"} as they are processed. You can cancel — rows already imported stay imported.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
        )
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("${state.importDone} of ${state.importTotal} rows", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${Math.round(fraction * 100)}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancel import") }
        }
    }
}

@Composable
private fun ImportSuccessDialog(
    state: ImportScreenState,
    created: Int,
    onViewTransactions: () -> Unit,
    onDone: () -> Unit,
) {
    GlassDialogCard(onDismiss = onDone) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(56.dp).clip(CircleShape)
                    .background(com.ezfinance.app.ui.theme.LocalAppColors.current.success.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = com.ezfinance.app.ui.theme.LocalAppColors.current.success,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                "Import complete",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                "Created $created rows in ${if (state.source == "ledger") "Ledger" else "Personal finance"}. ${state.importSkipped} skipped · 0 errors.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
        }
        EZButton("View transactions", onViewTransactions)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text("Done") }
        }
    }
}
