package com.ezfinance.app.ui.feature.inbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.ezfinance.app.data.capture.CaptureQueue
import com.ezfinance.app.data.capture.ScanEnhanceNoKeyException
import com.ezfinance.app.data.capture.ScanImageIO
import com.ezfinance.app.data.capture.confidencePctForTier
import com.ezfinance.app.data.capture.enhanceScanImage
import com.ezfinance.app.data.capture.processScanBitmap
import com.ezfinance.app.data.capture.ParserRegistry
import com.ezfinance.app.data.capture.classifySender
import com.ezfinance.app.data.capture.capturedDate
import com.ezfinance.app.data.munim.MunimAuditRepository
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

val inboxTabs = listOf("detected", "added", "dismissed")

fun inboxTabLabel(tab: String): String = when (tab) {
    "detected" -> "Detected"
    "added" -> "Added"
    else -> "Dismissed"
}

data class InboxUiState(
    val tab: String = "detected",
    val query: String = "",
    val notifications: List<NotificationRow> = emptyList(),
    val items: List<CapturedItem> = emptyList(),
    val detectedCount: Int = 0,
    val accounts: List<com.ezfinance.app.data.repository.Account> = emptyList(),
    val editAsLedger: Boolean = false,
    val showCreateAccount: Boolean = false,
    val createName: String = "",
    val createType: String = "savings",
    val createOpening: String = "0",
    val selectedIds: Set<String> = emptySet(),
    val editingId: String? = null,
    val editAmount: String = "",
    val editDirection: String = "debit",
    val editDate: String = "",
    val editCategory: String = "",
    val editAccountId: String? = null,
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val progress: String? = null,
    val message: String? = null,
    val error: String? = null,
    val enhancingId: String? = null,
)

class InboxViewModel(
    private val capture: CaptureRepository = CaptureRepository(),
    private val accountsRepository: AccountsRepository = AccountsRepository(),
    private val activityRepository: ActivityRepository = ActivityRepository(),
) : ViewModel() {

    val notifUnread: Int get() = _uiState.value.notifications.count { it.readAt == null }

    fun onQuery(value: String) = _uiState.update { it.copy(query = value) }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            activityRepository.markRead(id)
            loadNotifications()
        }
    }

    fun markAllNotificationsRead() {
        val ids = _uiState.value.notifications.filter { it.readAt == null }.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            activityRepository.markAllRead(ids)
            loadNotifications()
        }
    }

    private suspend fun loadNotifications() {
        val items = activityRepository.loadNotifications().getOrDefault(emptyList())
        _uiState.update { it.copy(notifications = items) }
    }

    private val _uiState = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = _uiState.asStateFlow()

    fun load(context: Context) {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            drainQueue(context)
            processSharedScans(context)
            loadNotifications()
            val accounts = accountsRepository.load().getOrNull()?.accounts.orEmpty()
            val count = capture.detectedCount()
            var loadError: String? = null
            val items = capture.load(_uiState.value.tab).fold(
                onSuccess = { it },
                onFailure = { throwable ->
                    loadError = "Inbox storage unavailable (${throwable.message}). " +
                        "Apply supabase/migrations/0011_capture_items.sql, then retry."
                    emptyList()
                },
            )
            _uiState.update {
                it.copy(
                    items = items,
                    accounts = accounts,
                    detectedCount = count,
                    isLoading = false,
                    error = loadError ?: it.error,
                )
            }
        }
    }

    fun selectTab(tab: String) {
        _uiState.update { it.copy(tab = tab, selectedIds = emptySet(), editingId = null) }
        viewModelScope.launch {
            capture.load(tab).fold(
                onSuccess = { items -> _uiState.update { it.copy(items = items) } },
                onFailure = { e -> _uiState.update { it.copy(error = e.message) } },
            )
        }
    }

    /** Parse queued receiver/listener captures and stage them (dedup is server-side). */
    private suspend fun drainQueue(context: Context) {
        val queued = withContext(Dispatchers.IO) { CaptureQueue.drain(context) }
        queued.forEach { item ->
            val parsed = ParserRegistry.parse(item.sender, item.body) ?: return@forEach
            capture.stage(item.source, item.sender, item.body, item.timestampEpochMs, parsed)
        }
    }

    /**
     * SMS inbox backfill v2 (refinement R3): sender-filtered (bank/UPI/wallet only —
     * non-bank SMS is never parsed), scanned in 30-day date chunks from the persisted
     * watermark to now, resumable across runs. Range from Settings → AutoCapture
     * (90d default / 1y / all). Cancellable by leaving the screen (VM scope).
     */
    fun runBackfill(context: Context) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, progress = "Scanning SMS inbox…", error = null) }
        viewModelScope.launch {
            val prefs = com.ezfinance.app.data.capture.CapturePrefs(context.applicationContext)
            val snapshot = prefs.preferences.first()
            val now = System.currentTimeMillis()
            val rangeStart = if (snapshot.backfillRangeDays > 0) {
                now - snapshot.backfillRangeDays.toLong() * 24 * 60 * 60 * 1000
            } else {
                0L
            }
            // Resume from watermark (1-day safety overlap; server dedup makes replays harmless).
            val start = maxOf(rangeStart, snapshot.lastBackfillMs - 24L * 60 * 60 * 1000, 0L)
            val chunkMs = 30L * 24 * 60 * 60 * 1000
            var staged = 0
            var cursorMs = start
            while (cursorMs < now) {
                val windowEnd = minOf(cursorMs + chunkMs, now)
                _uiState.update { it.copy(progress = "Scanning SMS…") }
                val windowCount = withContext(Dispatchers.IO) {
                    var count = 0
                    val cursor = context.contentResolver.query(
                        Telephony.Sms.Inbox.CONTENT_URI,
                        arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                        "${Telephony.Sms.DATE} >= ? AND ${Telephony.Sms.DATE} < ?",
                        arrayOf(cursorMs.toString(), windowEnd.toString()),
                        "${Telephony.Sms.DATE} ASC",
                    )
                    cursor?.use {
                        while (it.moveToNext()) {
                            val sender = it.getString(0).orEmpty()
                            // Sender pre-filter: bank/UPI/wallet only.
                            if (com.ezfinance.app.data.capture.classifySender(sender).kind ==
                                com.ezfinance.app.data.capture.SenderKind.UNKNOWN
                            ) {
                                continue
                            }
                            val body = it.getString(1).orEmpty()
                            val date = it.getLong(2)
                            val parsed = ParserRegistry.parse(sender, body) ?: continue
                            capture.stage("sms_backfill", sender, body, date, parsed)
                            count++
                        }
                    }
                    count
                }
                staged += windowCount
                prefs.setLastBackfillMs(windowEnd)
                cursorMs = windowEnd
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    progress = null,
                    message = if (staged > 0) {
                        "$staged payment(s) detected — review them below."
                    } else {
                        "No payments found in the selected SMS range."
                    },
                )
            }
            load(context)
        }
    }

    /**
     * Plan C1/G3: explicit-tap Munim enhancement of one scan. Sends the kept
     * image to the configured provider; the returned fields replace the
     * Detected fields (still requiring Add/edit re-confirm) at boosted
     * confidence. Never writes a transaction.
     */
    fun enhanceWithMunim(context: Context, item: CapturedItem) {
        if (_uiState.value.isBusy || _uiState.value.enhancingId != null) return
        val path = item.fields.originalPath ?: item.fields.thumbPath
        if (path.isNullOrBlank()) {
            _uiState.update { it.copy(error = "No image kept for this item to enhance.") }
            return
        }
        _uiState.update { it.copy(enhancingId = item.row.id, error = null, message = null) }
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { ScanImageIO.decodeNormalizedFile(java.io.File(path)) }.getOrNull()
                    ?: runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            }
            if (bitmap == null) {
                _uiState.update { it.copy(enhancingId = null, error = "Couldn't read the scanned image.") }
                return@launch
            }
            val result = enhanceScanImage(
                bitmap = bitmap,
                store = MunimStore(context.applicationContext),
                client = MunimClient(),
                audit = MunimAuditRepository(),
                auditItemId = item.row.id,
            )
            result.fold(
                onSuccess = { enh ->
                    val merged = item.fields.copy(
                        merchant = enh.merchant?.takeIf { it.isNotBlank() } ?: item.fields.merchant,
                        amount = enh.amount ?: item.fields.amount,
                        direction = when (enh.direction?.lowercase()) {
                            "credit", "in" -> "credit"
                            "debit", "out" -> "debit"
                            else -> item.fields.direction
                        },
                        categoryHint = enh.categoryHint ?: item.fields.categoryHint,
                        dateStr = enh.dateIso ?: item.fields.dateStr,
                    )
                    val newPct = minOf(99, maxOf(confidencePctForTier(item.row.confidence) + 15, 85))
                    capture.updateDetectedFields(item.row.id, merged, newPct.toString()).fold(
                        onSuccess = {
                            _uiState.update {
                                it.copy(
                                    enhancingId = null,
                                    message = "Enhanced with Munim — check the fields before adding.",
                                )
                            }
                            load(context)
                        },
                        onFailure = { e ->
                            _uiState.update { it.copy(enhancingId = null, error = e.message) }
                        },
                    )
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            enhancingId = null,
                            error = if (e is ScanEnhanceNoKeyException) {
                                "Add a provider key in Settings → Munim to enhance scans."
                            } else {
                                "Munim enhance failed: ${e.message}"
                            },
                        )
                    }
                },
            )
        }
    }

    /** Drain shared-screenshot files left by ShareActivity when it had no session yet. */
    private suspend fun processSharedScans(context: Context) {
        val dir = java.io.File(context.cacheDir, "shared_scan")
        val files = dir.listFiles()?.sortedBy { it.name }.orEmpty()
        var failures = 0
        files.forEach { file ->
            val bitmap = withContext(Dispatchers.IO) { ScanImageIO.decodeNormalizedFile(file) }
            if (bitmap == null) {
                failures++
                file.delete()
                return@forEach
            }
            processScanBitmap(context, capture, bitmap, file.name.removePrefix("shared_").removeSuffix(".jpg").toLongOrNull() ?: System.currentTimeMillis())
                .onFailure { failures++ }
            file.delete()
        }
        if (failures > 0) {
            _uiState.update { it.copy(error = "$failures shared image(s) could not be read") }
        }
    }

    private fun deleteScanFiles(item: CapturedItem) {
        listOfNotNull(item.fields.thumbPath, item.fields.originalPath).forEach { path ->
            runCatching { java.io.File(path).delete() }
        }
    }

    fun toggleSelected(id: String) = _uiState.update {
        it.copy(selectedIds = if (id in it.selectedIds) it.selectedIds - id else it.selectedIds + id)
    }

    fun startEdit(item: CapturedItem) {
        val inferred = inferAccountId(item)
        val senderClass = com.ezfinance.app.data.capture.classifySender(item.row.sender, item.row.source)
        val derivedOpening = derivedOpeningBalance(item)
        _uiState.update {
            it.copy(
                editingId = item.row.id,
                editAmount = item.fields.amount?.toString().orEmpty(),
                editDirection = item.fields.direction.ifBlank { "debit" },
                editDate = item.row.capturedAt.take(10),
                editCategory = item.fields.categoryHint.orEmpty(),
                editAccountId = inferred,
                editAsLedger = item.fields.suggestedContactId != null,
                showCreateAccount = false,
                createName = listOfNotNull(senderClass.label, item.fields.accountLast4?.let { "··$it" })
                    .joinToString(" "),
                createType = "savings",
                createOpening = derivedOpening?.toString() ?: "0",
            )
        }
    }

    /** Opening balance derived from the SMS balance-after (refinement round-2 lock). */
    private fun derivedOpeningBalance(item: CapturedItem): Double? {
        val balanceAfter = item.fields.balanceAfter ?: return null
        val amount = item.fields.amount ?: return null
        val signed = if (item.fields.direction == "credit") amount else -amount
        return balanceAfter - signed
    }

    fun cancelEdit() = _uiState.update { it.copy(editingId = null, showCreateAccount = false) }

    fun onEditAsLedger(value: Boolean) = _uiState.update { it.copy(editAsLedger = value) }
    fun onToggleCreateAccount() = _uiState.update { it.copy(showCreateAccount = !it.showCreateAccount) }
    fun onCreateName(value: String) = _uiState.update { it.copy(createName = value) }
    fun onCreateType(value: String) = _uiState.update { it.copy(createType = value) }
    fun onCreateOpening(value: String) = _uiState.update { it.copy(createOpening = value) }

    /** Create a new account for this capture's unknown card and link it (refinement §4.2). */
    fun createAccountForItem(item: CapturedItem) {
        val state = _uiState.value
        val name = state.createName.trim()
        if (name.isBlank()) {
            _uiState.update { it.copy(error = "Name the new account first.") }
            return
        }
        val opening = state.createOpening.toDoubleOrNull() ?: 0.0
        val last4 = item.fields.accountLast4
        val senderClass = com.ezfinance.app.data.capture.classifySender(item.row.sender, item.row.source)
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            accountsRepository.create(
                com.ezfinance.app.data.repository.AccountInput(
                    name = name,
                    type = state.createType,
                    currency = item.fields.currency,
                    openingBalance = opening,
                    institution = senderClass.label,
                    notes = last4?.let { "Card ··$it" },
                ),
            ).fold(
                onSuccess = { created ->
                    capture.upsertAccountLink(senderClass.bankKey, last4, created.id)
                    val accounts = accountsRepository.load().getOrNull()?.accounts.orEmpty()
                    _uiState.update {
                        it.copy(
                            accounts = accounts,
                            editAccountId = created.id,
                            showCreateAccount = false,
                            isBusy = false,
                            message = "Account created and linked.",
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not create the account") }
                },
            )
        }
    }

    fun onEditAmount(value: String) = _uiState.update { it.copy(editAmount = value) }
    fun onEditDirection(value: String) = _uiState.update { it.copy(editDirection = value) }
    fun onEditDate(value: String) = _uiState.update { it.copy(editDate = value) }
    fun onEditCategory(value: String) = _uiState.update { it.copy(editCategory = value) }
    fun onEditAccount(id: String) = _uiState.update { it.copy(editAccountId = id) }

    /**
     * Refinement R1: suggested (learned link / loaded resolution) first, then exact
     * last-4 match with matching currency. No silent first-account fallback —
     * unresolved returns null and the editor requires an explicit link/pick.
     */
    private fun inferAccountId(item: CapturedItem): String? {
        item.fields.suggestedAccountId?.let { return it }
        val last4 = item.fields.accountLast4 ?: return null
        val accounts = _uiState.value.accounts
        return accounts.firstOrNull {
            it.last4 == last4 && it.currency.equals(item.fields.currency, ignoreCase = true)
        }?.id
    }

    fun addOne(item: CapturedItem, context: Context) {
        val state = _uiState.value
        val amount = state.editAmount.toDoubleOrNull() ?: item.fields.amount
        if (amount == null) {
            _uiState.update { it.copy(error = "Enter an amount first, then add this payment.") }
            return
        }
        val date = state.editDate.ifBlank { item.row.capturedAt.take(10) }
        val contactId = item.fields.suggestedContactId
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            // Refinement R4: strong contact match defaults to a Ledger entry (toggle in editor).
            val result = if (state.editAsLedger && contactId != null) {
                capture.addLedger(
                    item = item,
                    contactId = contactId,
                    direction = state.editDirection,
                    amount = amount,
                    date = date,
                )
            } else {
                val accountId = state.editAccountId ?: inferAccountId(item)
                if (accountId == null) {
                    Result.failure(IllegalStateException("Link or pick an account first — create one if this card is new."))
                } else {
                    capture.add(
                        item = item,
                        accountId = accountId,
                        category = state.editCategory.ifBlank { null },
                        direction = state.editDirection,
                        amount = amount,
                        date = date,
                    )
                }
            }
            result.fold(
                onSuccess = {
                    deleteScanFiles(item)
                    _uiState.update { it.copy(isBusy = false, editingId = null, message = "Added.") }
                    load(context)
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not add this payment") }
                },
            )
        }
    }

    /**
     * Quick add without opening the editor — only when the account resolves
     * confidently and no Ledger suggestion needs a decision (refinement R1/R4).
     */
    fun quickAdd(item: CapturedItem, context: Context) {
        startEdit(item)
        if (item.fields.suggestedContactId != null || inferAccountId(item) == null) {
            _uiState.update { it.copy(error = "Link or pick an account first — create one if this card is new.") }
            return
        }
        addOne(item, context)
    }

    fun addSelected(context: Context) {
        val state = _uiState.value
        val targets = state.items.filter { it.row.id in state.selectedIds }
        if (targets.isEmpty()) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            var added = 0
            var failure: String? = null
            for (item in targets) {
                val itemAmount = item.fields.amount
                if (itemAmount == null) {
                    failure = "One detected item has no amount — open it to enter one."
                    break
                }
                val contactId = item.fields.suggestedContactId
                val accountId = inferAccountId(item)
                if (contactId == null && accountId == null) {
                    failure = "Link or pick an account first, then add detected payments."
                    break
                }
                val batchResult = if (contactId != null) {
                    capture.addLedger(
                        item = item,
                        contactId = contactId,
                        direction = item.fields.direction.ifBlank { "debit" },
                        amount = itemAmount,
                        date = item.row.capturedAt.take(10),
                    )
                } else {
                    capture.add(
                        item = item,
                        accountId = accountId!!,
                        category = item.fields.categoryHint,
                        direction = item.fields.direction.ifBlank { "debit" },
                        amount = itemAmount,
                        date = item.row.capturedAt.take(10),
                    )
                }
                batchResult.fold(
                    onSuccess = { added++; deleteScanFiles(item) },
                    onFailure = { failure = it.message },
                )
                if (failure != null) break
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    selectedIds = emptySet(),
                    message = if (added > 0) "Added $added payment(s)." else null,
                    error = failure,
                )
            }
            load(context)
        }
    }

    fun dismiss(item: CapturedItem, context: Context) {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            capture.dismiss(item.row.id).fold(
                onSuccess = {
                    deleteScanFiles(item)
                    _uiState.update { it.copy(isBusy = false) }
                    load(context)
                },
                onFailure = { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } },
            )
        }
    }
}

fun hasSmsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

/** Inbox (AutoCapture): confirm-each staging. Nothing posts until the user taps Add. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: InboxViewModel = androidx.lifecycle.viewmodel.compose.viewModel { InboxViewModel() },
    modifier: Modifier = Modifier,
    onSaveAsBill: (CapturedItem) -> Unit = {},
    onOpenCaptureScan: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val smsGranted = remember { hasSmsPermission(context) }
    LaunchedEffect(Unit) { viewModel.load(context) }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectorTrack(
            options = inboxTabs,
            selected = state.tab,
            onSelect = viewModel::selectTab,
            label = { inboxTabLabel(it) },
            badgeFor = { tab -> if (tab == "detected") state.detectedCount else null },
        )
        if (state.tab == "detected") {
            EZField("Search detected payments…", state.query, viewModel::onQuery)
        }
        if (state.tab == "detected") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (smsGranted) {
                    EZButton(
                        if (state.isBusy) "Scanning…" else "Scan SMS inbox",
                        onClick = { viewModel.runBackfill(context) },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f),
                    )
                }
                EZButton(
                    "Scan",
                    onClick = onOpenCaptureScan,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f),
                )
                if (state.selectedIds.isNotEmpty()) {
                    EZButton(
                        "Add selected (${state.selectedIds.size})",
                        onClick = { viewModel.addSelected(context) },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            state.progress?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        state.message?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        state.error?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.items.isEmpty() -> Text(
                when (state.tab) {
                    "detected" -> if (smsGranted) {
                        "Nothing detected yet. Scan your SMS inbox or enable live capture in Settings."
                    } else {
                        "Nothing detected yet. Grant SMS permission to scan for payments, or enable live capture in Settings."
                    }
                    "added" -> "Nothing added from the inbox yet."
                    else -> "Nothing dismissed yet."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(Modifier.fillMaxSize().weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {
                val visibleItems = if (state.query.isBlank()) state.items else state.items.filter { item ->
                    val q = state.query.trim().lowercase()
                    (item.fields.merchant?.lowercase()?.contains(q) == true) ||
                        (item.row.sender.lowercase().contains(q)) ||
                        item.fields.amount.toString().contains(q)
                }
                items(visibleItems, key = { it.row.id }) { item ->
                    DetectedCard(
                        item = item,
                        state = state,
                        viewModel = viewModel,
                        onChanged = { viewModel.load(context) },
                        onSaveAsBill = { onSaveAsBill(item) },
                    )
                }
                if (state.tab == "detected" && state.notifications.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Notifications",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.notifications.any { it.readAt == null }) {
                        item {
                            TextButton(onClick = viewModel::markAllNotificationsRead) { Text("Mark all read") }
                        }
                    }
                    items(state.notifications, key = { "notif-${it.id}" }) { notif ->
                        Pressable(
                            onClick = { if (notif.readAt == null) viewModel.markNotificationRead(notif.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            EZCard {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            notif.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (notif.readAt == null) FontWeight.SemiBold else FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        notif.body?.takeIf { it.isNotBlank() }?.let { body ->
                                            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            "${notif.kind.replace('_', ' ')} · ${notif.createdAt.take(10)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (notif.readAt == null) {
                                        Box(
                                            Modifier
                                                .size(9.dp)
                                                .clip(com.kyant.shapes.Capsule())
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
        }
        if (state.error != null) {
            EZErrorState(message = "Could not load inbox.", onRetry = { viewModel.load(context) })
        }
    }
}

@Composable
private fun DetectedCard(
    item: CapturedItem,
    state: InboxUiState,
    viewModel: InboxViewModel,
    onChanged: () -> Unit,
    onSaveAsBill: () -> Unit = {},
) {
    val context = LocalContext.current
    val fields = item.fields
    val isCredit = fields.direction == "credit"
    val editing = state.editingId == item.row.id
    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val thumb = item.fields.thumbPath?.let { path ->
                remember(path) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
            }
            if (thumb != null) {
                Image(
                    thumb.asImageBitmap(),
                    contentDescription = "Scanned image",
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(8.dp))
            }
            if (state.tab == "detected") {
                Checkbox(
                    checked = item.row.id in state.selectedIds,
                    onCheckedChange = { viewModel.toggleSelected(item.row.id) },
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${item.row.capturedAt.take(10)} · ${sourceLabel(item.row.source)} · ${item.row.sender}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                fields.amount?.let { amount -> (if (isCredit) "+" else "−") + money(fields.currency, amount) }
                    ?: "Amount missing",
                style = MaterialTheme.typography.titleMedium,
                color = if (isCredit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("${confidencePctForTier(item.row.confidence)}% confidence")
            fields.categoryHint?.let { Chip(it) }
            fields.accountLast4?.let { Chip("··$it") }
            if (item.row.possibleDuplicate) Chip("Possible duplicate")
            if (item.possibleTransfer) Chip("Possible own transfer")
        }
        if (confidencePctForTier(item.row.confidence) < 75 && item.row.rawBody != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                item.row.rawBody,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.tab == "detected") {
            Spacer(Modifier.height(8.dp))
            if (editing) {
                EZSegmentedSelector(
                    options = listOf("debit" to "Money out", "credit" to "Money in"),
                    selected = listOf("debit" to "Money out", "credit" to "Money in")
                        .firstOrNull { it.first == state.editDirection } ?: ("debit" to "Money out"),
                    onSelect = { viewModel.onEditDirection(it.first) },
                    label = { it.second },
                )
                EZField("Amount", state.editAmount, viewModel::onEditAmount)
                EZField("Date (YYYY-MM-DD)", state.editDate, viewModel::onEditDate)
                EZField("Category", state.editCategory, viewModel::onEditCategory)
                if (item.fields.suggestedContactId != null) {
                    Text(
                        "Looks like a contact payment — add as a Ledger entry?",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    EZSegmentedSelector(
                        options = listOf("transaction" to "Transaction", "ledger" to "Ledger entry"),
                        selected = listOf("transaction" to "Transaction", "ledger" to "Ledger entry")
                            .firstOrNull { (it.first == "ledger") == state.editAsLedger } ?: ("transaction" to "Transaction"),
                        onSelect = { viewModel.onEditAsLedger(it.first == "ledger") },
                        label = { it.second },
                    )
                }
                if (state.accounts.isNotEmpty()) {
                    EZPillRow(
                        options = state.accounts,
                        selected = state.accounts.firstOrNull { it.id == state.editAccountId } ?: state.accounts.first(),
                        onSelect = { viewModel.onEditAccount(it.id) },
                        label = { account ->
                            listOfNotNull(account.name, account.last4?.let { "··$it" }).joinToString(" ")
                        },
                    )
                }
                if (item.fields.accountLast4 != null && state.editAccountId == null && item.fields.suggestedAccountId == null) {
                    val senderClass = remember(item.row.sender, item.row.source) {
                        classifySender(item.row.sender, item.row.source)
                    }
                    Text(
                        "New card ··${item.fields.accountLast4}" +
                            (senderClass.label?.let { " ($it)" } ?: "") +
                            " — link it to an account above, or create one.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = viewModel::onToggleCreateAccount, enabled = !state.isBusy) {
                        Text("Create account for this card")
                    }
                    if (state.showCreateAccount) {
                        EZField("Account name", state.createName, viewModel::onCreateName)
                        EZPillRow(
                            options = listOf("savings", "checking", "cash", "credit", "investment", "other"),
                            selected = state.createType,
                            onSelect = viewModel::onCreateType,
                            label = { it.replaceFirstChar { c -> c.uppercaseChar() } },
                        )
                        EZField("Opening balance", state.createOpening, viewModel::onCreateOpening)
                        Text(
                            "Opening balance defaults to the balance stated in this message (editable).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        EZButton(
                            "Create & link",
                            onClick = { viewModel.createAccountForItem(item) },
                            enabled = !state.isBusy,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EZButton(
                        if (state.editAsLedger && item.fields.suggestedContactId != null) "Add ledger entry" else "Add transaction",
                        onClick = { viewModel.addOne(item, context) },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::cancelEdit, enabled = !state.isBusy) { Text("Cancel") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EZButton("Add", onClick = { viewModel.quickAdd(item, context) }, enabled = !state.isBusy, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.startEdit(item) }, enabled = !state.isBusy) { Text("Edit") }
                    TextButton(onClick = { viewModel.dismiss(item, context) }, enabled = !state.isBusy) { Text("Dismiss") }
                    if (item.row.source == "scan") {
                        TextButton(onClick = { onSaveAsBill() }, enabled = !state.isBusy) { Text("Save as bill") }
                    }
                }
                if (item.row.source == "scan") {
                    Spacer(Modifier.height(2.dp))
                    TextButton(
                        onClick = { viewModel.enhanceWithMunim(context, item) },
                        enabled = !state.isBusy && state.enhancingId == null,
                    ) {
                        Text(if (state.enhancingId == item.row.id) "Enhancing…" else "Enhance with Munim")
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun Chip(text: String) {
    Box(
        Modifier
            .clip(Capsule())
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule())
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

fun sourceLabel(source: String): String = when (source) {
    "sms_backfill" -> "SMS scan"
    "sms_live" -> "SMS live"
    "notification" -> "Notification"
    else -> source
}
