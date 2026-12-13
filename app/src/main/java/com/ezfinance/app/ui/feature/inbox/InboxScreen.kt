package com.ezfinance.app.ui.feature.inbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
    /** Live SMS-backfill run state (persisted by BackfillService; null until first emit). */
    val backfill: com.ezfinance.app.data.capture.BackfillRunState? = null,
    val showBackfillModal: Boolean = false,
    /** updatedAtMs of the backfill banner the user dismissed (done/interrupted cards). */
    val dismissedBackfillAt: Long = 0L,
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

    private var observingBackfill = false

    /**
     * Observe the persisted backfill run (written by BackfillService each batch).
     * A persisted "running" with no live service (process was killed) is shown
     * as interrupted — the exact cursor makes Resume precise. On completion the
     * detected list refreshes automatically.
     */
    private fun observeBackfill(context: Context) {
        if (observingBackfill) return
        observingBackfill = true
        val appContext = context.applicationContext
        viewModelScope.launch {
            com.ezfinance.app.data.capture.CapturePrefs(appContext).preferences.collect { snapshot ->
                val raw = snapshot.backfill
                val effective = if (raw.status == "running" &&
                    !com.ezfinance.app.data.capture.BackfillService.isRunningNow
                ) {
                    raw.copy(status = "interrupted")
                } else {
                    raw
                }
                val previousStatus = _uiState.value.backfill?.status
                _uiState.update { it.copy(backfill = effective) }
                if (effective.status == "done" && previousStatus != "done" && effective.updatedAtMs > 0) {
                    load(appContext)
                }
            }
        }
    }

    fun load(context: Context) {
        observeBackfill(context)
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
     * SMS backfill now runs in BackfillService (foreground service): it survives
     * screen-off/backgrounding, persists an exact per-SMS cursor every batch,
     * and reports honest counters. The VM only starts/pauses/resumes/cancels it
     * and mirrors the persisted state into the UI via [observeBackfill].
     * Dismissing the modal never stops the scan (user-locked decision).
     */
    fun startBackfill(context: Context) {
        val appContext = context.applicationContext
        if (!com.ezfinance.app.data.capture.BackfillService.isRunningNow) {
            ContextCompat.startForegroundService(
                appContext,
                com.ezfinance.app.data.capture.BackfillService.startIntent(appContext),
            )
        }
        _uiState.update { it.copy(showBackfillModal = true, error = null) }
    }

    fun resumeBackfill(context: Context) {
        val appContext = context.applicationContext
        if (!com.ezfinance.app.data.capture.BackfillService.isRunningNow) {
            ContextCompat.startForegroundService(
                appContext,
                com.ezfinance.app.data.capture.BackfillService.startIntent(appContext),
            )
        }
        _uiState.update { it.copy(showBackfillModal = true, error = null) }
    }

    fun pauseBackfill(context: Context) {
        val appContext = context.applicationContext
        if (com.ezfinance.app.data.capture.BackfillService.isRunningNow) {
            appContext.startService(
                com.ezfinance.app.data.capture.BackfillService.actionIntent(
                    appContext,
                    com.ezfinance.app.data.capture.BackfillService.ACTION_PAUSE,
                ),
            )
        }
    }

    fun cancelBackfill(context: Context) {
        val appContext = context.applicationContext
        appContext.startService(
            com.ezfinance.app.data.capture.BackfillService.actionIntent(
                appContext,
                com.ezfinance.app.data.capture.BackfillService.ACTION_CANCEL,
            ),
        )
        _uiState.update { it.copy(showBackfillModal = false) }
    }

    fun openBackfillModal() = _uiState.update { it.copy(showBackfillModal = true) }

    fun closeBackfillModal() = _uiState.update { it.copy(showBackfillModal = false) }

    fun dismissBackfillBanner() = _uiState.update {
        it.copy(dismissedBackfillAt = it.backfill?.updatedAtMs ?: 0L)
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
    // POST_NOTIFICATIONS (Android 13+): requested on first scan tap so the
    // foreground-service progress notification is visible. Scan proceeds either way.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.startBackfill(context) }
    val onScanTap: () -> Unit = {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startBackfill(context)
        }
    }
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
                    val bf = state.backfill
                    EZButton(
                        when {
                            bf?.status == "running" -> "Scanning… ${bf.percent}%"
                            bf?.isResumable == true -> "Resume scan (${bf.percent}%)"
                            else -> "Scan SMS inbox"
                        },
                        onClick = onScanTap,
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
            BackfillBanner(
                state = state,
                onView = viewModel::openBackfillModal,
                onResume = { viewModel.resumeBackfill(context) },
                onDismiss = viewModel::dismissBackfillBanner,
            )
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
    if (state.showBackfillModal) {
        BackfillModal(
            state = state.backfill ?: com.ezfinance.app.data.capture.BackfillRunState(),
            onDismissToBackground = viewModel::closeBackfillModal,
            onPause = { viewModel.pauseBackfill(context) },
            onResume = { viewModel.resumeBackfill(context) },
            onCancelScan = { viewModel.cancelBackfill(context) },
        )
    }
}

/** Indian-grouping count for scan numbers (4,790 not 4790). */
private fun fmtCount(value: Int): String =
    java.text.NumberFormat.getNumberInstance(Locale("en", "IN")).format(value)

private fun fmtScanDate(epochMs: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
}.getOrDefault("")

/**
 * Persistent Inbox affordance for the background SMS scan:
 * running → slim progress row with View; paused/interrupted/failed → Resume
 * card (exact cursor makes resume precise); done → summary until dismissed.
 */
@Composable
private fun BackfillBanner(
    state: InboxUiState,
    onView: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
) {
    val bf = state.backfill ?: return
    if (bf.status == "idle" || bf.updatedAtMs == state.dismissedBackfillAt) return
    when (bf.status) {
        "running" -> Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Scanning SMS… ${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} • ${bf.percent}% • ${bf.foundCount} found",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onView) { Text("View") }
        }
        "paused", "interrupted", "failed" -> EZCard {
            val headline = when (bf.status) {
                "paused" -> "SMS scan paused at ${bf.percent}%"
                "failed" -> "SMS scan stopped at ${bf.percent}%"
                else -> "SMS scan interrupted at ${bf.percent}%"
            }
            Text(headline, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} messages scanned • ${bf.foundCount} new found. " +
                    "Resume continues from the exact next message.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton("Resume scan", onClick = onResume, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
        "done" -> EZCard {
            Text(
                "Scan complete",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} messages scanned • " +
                    "${bf.foundCount} new found • ${bf.mergedCount} merged • ${bf.duplicateCount} already seen. " +
                    "Review them below before adding anything.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }
    }
}

@Composable
private fun BackfillStatRow(label: String, value: Int, isError: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            fmtCount(value),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Full-transparency scan modal (mirrors the reference pattern: live count,
 * percentage, and a merchant feed chip) in the app's glass-dialog idiom.
 * Dismissing it NEVER stops the scan — "Run in background" hands progress to
 * the persistent notification; Pause/Cancel are explicit actions.
 */
@Composable
private fun BackfillModal(
    state: com.ezfinance.app.data.capture.BackfillRunState,
    onDismissToBackground: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancelScan: () -> Unit,
) {
    val isRunning = state.status == "running"
    val isResumable = state.status in setOf("paused", "interrupted", "failed")
    val isDone = state.status == "done"
    val title = when (state.status) {
        "running" -> "Scanning SMS inbox"
        "paused" -> "Scan paused"
        "done" -> "Scan complete"
        "failed" -> "Scan stopped"
        "interrupted" -> "Scan interrupted"
        else -> "SMS scan"
    }
    val subtitle = when (state.status) {
        "done" -> "Every message in the selected range was checked. Detected payments are waiting in your Inbox below — nothing is posted without your review."
        "paused", "interrupted", "failed" -> "The scan stopped safely. Resume picks up at the exact next message — already-checked messages are not re-counted as found."
        else -> "Reading bank & UPI messages stored on this phone, oldest first. Detected payments wait in your Inbox — nothing posts to your accounts without your review."
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissToBackground) {
        Box(
            Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .padding(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isRunning) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                        )
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { state.fraction },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (state.totalCount > 0) {
                            "${fmtCount(state.scannedCount)} of ${fmtCount(state.totalCount)} messages"
                        } else {
                            "Counting messages in range…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${state.percent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val merchant = state.lastMerchant
                if (merchant != null && state.foundCount + state.mergedCount > 0) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                merchant,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                "${state.lastCategory ?: "Payment"} • ${fmtCount(state.foundCount + state.mergedCount)} found",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BackfillStatRow("New payments found", state.foundCount)
                    BackfillStatRow("Merged from another source", state.mergedCount)
                    BackfillStatRow("Already seen — skipped", state.duplicateCount)
                    BackfillStatRow("Not bank / UPI — skipped", state.skippedNonBankCount)
                    BackfillStatRow("Not a payment — skipped", state.skippedNotPaymentCount)
                    if (state.failedCount > 0) {
                        BackfillStatRow("Failed to save", state.failedCount, isError = true)
                    }
                }
                if (state.rangeEndMs > 0) {
                    Text(
                        "Range ${fmtScanDate(state.rangeStartMs)} – ${fmtScanDate(state.rangeEndMs)} • " +
                            "runs on this phone; progress continues in the notification if you close this.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    isRunning -> {
                        EZButton("Run in background", onClick = onDismissToBackground)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onPause) { Text("Pause") }
                            TextButton(onClick = onCancelScan) { Text("Cancel scan") }
                        }
                    }
                    isResumable -> {
                        EZButton("Resume scan", onClick = onResume)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onDismissToBackground) { Text("Close") }
                            TextButton(onClick = onCancelScan) { Text("Cancel scan") }
                        }
                    }
                    isDone -> {
                        EZButton("Review detected payments", onClick = onDismissToBackground)
                    }
                    else -> {
                        TextButton(onClick = onDismissToBackground) { Text("Close") }
                    }
                }
            }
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
