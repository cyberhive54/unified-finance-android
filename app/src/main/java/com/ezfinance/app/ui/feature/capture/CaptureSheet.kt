package com.ezfinance.app.ui.feature.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.capture.GroupRef
import com.ezfinance.app.data.capture.ScanEngine
import com.ezfinance.app.data.capture.ScanEnhanceNoKeyException
import com.ezfinance.app.data.capture.ScanImageIO
import com.ezfinance.app.data.capture.ScanResult
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.capture.VoiceRecognizer
import com.ezfinance.app.data.capture.captureActionLabels
import com.ezfinance.app.data.capture.enhanceScanImage
import com.ezfinance.app.data.capture.isComplexCaptureIntent
import com.ezfinance.app.data.capture.parseScan
import com.ezfinance.app.data.capture.parseVoice
import com.ezfinance.app.data.capture.tierForPct
import com.ezfinance.app.data.capture.voiceErrorMessage
import com.ezfinance.app.data.munim.MunimAuditRepository
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.feature.voice.formatCaptureAmount
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class CaptureMode(val label: String) {
    TYPE("Type"), SPEAK("Speak"), SCAN("Scan"),
}

/**
 * Pure holder for capture state (plan C2): switching modes retains each
 * mode's in-progress input (typed text/parse, transcript/parse, scan result).
 */
data class CaptureSheetState(
    val mode: CaptureMode = CaptureMode.TYPE,
    val typedText: String = "",
    val typedParse: VoiceParse? = null,
    val listening: Boolean = false,
    val partial: String = "",
    val transcript: String = "",
    val voiceParse: VoiceParse? = null,
    val voiceError: String? = null,
    val permissionDenied: Boolean = false,
    val scanBusy: Boolean = false,
    val scanProgress: String? = null,
    val scanError: String? = null,
    val scanResult: ScanResult? = null,
    val scanThumb: Bitmap? = null,
    val enhancedNote: String? = null,
    val enhancing: Boolean = false,
) {
    val activeParse: VoiceParse? get() = if (mode == CaptureMode.SPEAK) voiceParse else typedParse
    val complex: Boolean get() = mode == CaptureMode.TYPE && isComplexCaptureIntent(typedText)
    val confidencePct: Int
        get() = scanResult?.confidencePct ?: activeParse?.confidencePct ?: 0

    fun withMode(next: CaptureMode): CaptureSheetState = copy(mode = next)
    fun withTypedText(text: String): CaptureSheetState = copy(typedText = text, typedParse = null)
    fun withTypedParse(parse: VoiceParse?): CaptureSheetState = copy(typedParse = parse)
    fun withVoiceFinal(text: String, parse: VoiceParse): CaptureSheetState =
        copy(listening = false, partial = "", transcript = text, voiceParse = parse, permissionDenied = false)
    fun withScanResult(result: ScanResult, thumb: Bitmap?): CaptureSheetState =
        copy(scanBusy = false, scanProgress = null, scanError = null, scanResult = result, scanThumb = thumb, enhancedNote = null)
}

class CaptureViewModel(
    private val recognizer: VoiceRecognizer,
    private val munimStore: MunimStore,
    private val contactsRepository: ContactsRepository = ContactsRepository(),
    private val groupsRepository: GroupsRepository = GroupsRepository(),
    private val captureRepository: CaptureRepository = CaptureRepository(),
    private val munimClient: MunimClient = MunimClient(),
    private val audit: MunimAuditRepository = MunimAuditRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(CaptureSheetState())
    val state: StateFlow<CaptureSheetState> = _state.asStateFlow()

    private var contactNames: List<String> = emptyList()
    private var groupRefs: List<GroupRef> = emptyList()
    private var scanFullBitmap: Bitmap? = null
    private var scanOcrText: String = ""

    init {
        viewModelScope.launch { loadRefs() }
    }

    private suspend fun loadRefs() {
        val contacts = runCatching { contactsRepository.load().getOrThrow() }.getOrNull()
        val namesById = contacts?.contacts?.associate { it.contact.id to it.contact.name }.orEmpty()
        contactNames = contacts?.contacts?.map { it.contact.name }.orEmpty()
        val summaries = runCatching { groupsRepository.load().getOrThrow() }.getOrDefault(emptyList())
        groupRefs = summaries.map { summary ->
            GroupRef(
                id = summary.id,
                name = summary.name,
                memberNames = summary.memberNets.mapNotNull { namesById[it.memberId] }.distinct(),
            )
        }
    }

    fun setMode(mode: CaptureMode) = _state.update { it.withMode(mode) }

    /* ---- Type ---- */
    fun onTypedChange(text: String) = _state.update { it.withTypedText(text) }

    /** Debounced by the UI (~150ms): same deterministic parser as speech. */
    fun applyTypedParse() {
        val text = _state.value.typedText
        val parse = if (text.isBlank()) null else parseVoice(text, contactNames, groupRefs)
        _state.update { it.withTypedParse(parse) }
    }

    /* ---- Speak ---- */
    fun startListening() {
        if (!recognizer.isAvailable()) {
            _state.update {
                it.copy(
                    listening = false,
                    voiceError = "Speech recognition isn't available on this device. Type instead.",
                )
            }
            return
        }
        _state.update { it.copy(listening = true, partial = "", voiceError = null, permissionDenied = false) }
        recognizer.start(
            onPartial = { text -> _state.update { it.copy(partial = text, listening = true) } },
            onFinal = { text ->
                val parse = parseVoice(text, contactNames, groupRefs)
                _state.update { it.withVoiceFinal(text, parse) }
            },
            onError = { code ->
                _state.update { it.copy(listening = false, voiceError = voiceErrorMessage(code)) }
            },
        )
    }

    fun stopListening() = recognizer.stop()

    fun cancelListening() {
        recognizer.cancel()
        recognizer.destroy()
        _state.update { it.copy(listening = false, partial = "", voiceParse = null, transcript = "") }
    }

    fun markPermissionDenied() = _state.update { it.copy(permissionDenied = true, listening = false) }

    /* ---- Scan ---- */
    fun onScanUri(context: android.content.Context, uri: Uri) {
        if (_state.value.scanBusy) return
        _state.update { it.copy(scanBusy = true, scanProgress = "Reading image…", scanError = null) }
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { ScanImageIO.decodeNormalized(context, uri) }
            if (bitmap == null) {
                _state.update { it.copy(scanBusy = false, scanProgress = null, scanError = "Couldn't read that image") }
                return@launch
            }
            _state.update { it.copy(scanProgress = "Scanning text…") }
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val ocrBitmap = ScanImageIO.downscale(bitmap, 2048)
                    val text = ScanEngine().recognizeText(ocrBitmap)
                    val result = parseScan(text.lines())
                    Triple(bitmap, text, result)
                }
            }
            outcome.fold(
                onSuccess = { (full, text, result) ->
                    if (result == null) {
                        _state.update {
                            it.copy(scanBusy = false, scanProgress = null, scanError = "No amount found in that image")
                        }
                    } else {
                        scanFullBitmap = full
                        scanOcrText = text
                        val thumb = ScanImageIO.downscale(full, 240)
                        _state.update { state -> state.withScanResult(result, thumb) }
                    }
                },
                onFailure = { e ->
                    _state.update { it.copy(scanBusy = false, scanProgress = null, scanError = e.message ?: "Scan failed") }
                },
            )
        }
    }

    /** Stage the scanned preview into Inbox Detected (same path as Inbox scan). */
    fun stageScan(context: android.content.Context, onDone: (Boolean) -> Unit) {
        val result = _state.value.scanResult ?: return onDone(false)
        val full = scanFullBitmap ?: return onDone(false)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val takenAt = System.currentTimeMillis()
                    val ocrBitmap = ScanImageIO.downscale(full, 2048)
                    val thumbFile = File(context.cacheDir, "scan_thumbs/$takenAt.jpg")
                    ScanImageIO.saveJpeg(ocrBitmap, thumbFile)
                    val originalFile = File(context.cacheDir, "scan_images/$takenAt.jpg")
                    ScanImageIO.saveJpeg(full, originalFile)
                    captureRepository.stage(
                        sourceName = "scan",
                        sender = "",
                        body = scanOcrText,
                        timestampEpochMs = takenAt,
                        parsed = result.parsed,
                        thumbPath = thumbFile.absolutePath,
                        originalPath = originalFile.absolutePath,
                        dateIso = result.dateIso,
                    ).getOrThrow()
                }.isSuccess
            }
            onDone(ok)
        }
    }

    /** Explicit-tap Munim enhancement of the current scan preview (never auto-writes). */
    fun enhanceScan() {
        val bitmap = scanFullBitmap ?: return
        val current = _state.value.scanResult ?: return
        if (_state.value.enhancing) return
        _state.update { it.copy(enhancing = true, scanError = null) }
        viewModelScope.launch {
            val result = enhanceScanImage(bitmap, munimStore, munimClient, audit, auditItemId = null)
            result.fold(
                onSuccess = { enh ->
                    val mergedParsed = current.parsed.copy(
                        merchant = enh.merchant?.takeIf { it.isNotBlank() } ?: current.parsed.merchant,
                        amount = enh.amount ?: current.parsed.amount,
                        direction = when (enh.direction?.lowercase()) {
                            "credit", "in" -> "credit"
                            "debit", "out" -> "debit"
                            else -> current.parsed.direction
                        },
                        categoryHint = enh.categoryHint ?: current.parsed.categoryHint,
                        confidence = tierForPct(
                            minOf(99, maxOf(current.confidencePct + 15, 85)),
                        ),
                    )
                    val merged = current.copy(parsed = mergedParsed, dateIso = enh.dateIso ?: current.dateIso)
                    _state.update {
                        it.withScanResult(merged, it.scanThumb).copy(
                            enhancing = false,
                            enhancedNote = "Enhanced with Munim — check the fields before adding.",
                        )
                    }
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(
                            enhancing = false,
                            scanError = if (e is ScanEnhanceNoKeyException) {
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

    override fun onCleared() {
        recognizer.destroy()
        super.onCleared()
    }
}

/**
 * Unified local-first capture sheet (plan C2): Type | Speak | Scan converge on
 * live preview + numeric confidence + the §3.2 wording ladder. Nothing leaves
 * the device except via the explicit Munim escalation buttons (transcript text
 * or the scan image); audio itself is never sent anywhere.
 */
@Composable
fun CaptureSheet(
    initialMode: CaptureMode = CaptureMode.TYPE,
    onParsed: (VoiceParse) -> Unit = {},
    onSendToMunimText: (String) -> Unit = {},
    onManual: () -> Unit = {},
    onStagedToInbox: () -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val viewModel: CaptureViewModel = viewModel {
        CaptureViewModel(
            recognizer = VoiceRecognizer(context.applicationContext),
            munimStore = MunimStore(context.applicationContext),
        )
    }
    val state by viewModel.state.collectAsState()

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraUri?.let { viewModel.onScanUri(context, it) }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.onScanUri(context, uri)
    }
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) viewModel.startListening() else viewModel.markPermissionDenied()
    }

    LaunchedEffect(Unit) {
        viewModel.setMode(initialMode)
        if (initialMode == CaptureMode.SPEAK) {
            if (permissionGranted) viewModel.startListening() else viewModel.markPermissionDenied()
        }
    }
    LaunchedEffect(state.typedText) {
        kotlinx.coroutines.delay(150)
        viewModel.applyTypedParse()
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Capture",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Close capture")
            }
        }
        Spacer(Modifier.height(8.dp))
        SelectorTrack(
            options = CaptureMode.entries,
            selected = state.mode,
            onSelect = viewModel::setMode,
            label = { it.label },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))

        when (state.mode) {
            CaptureMode.TYPE -> {
                EZField(
                    "What happened? e.g. kal 500 swiggy split with rahul",
                    state.typedText,
                    viewModel::onTypedChange,
                    singleLine = false,
                )
                Spacer(Modifier.height(8.dp))
                val parse = state.typedParse
                if (parse != null) {
                    if (state.complex) {
                        Text(
                            "This needs Munim — the local parser can't finish it.",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    ParsePreview(parse)
                    Spacer(Modifier.height(8.dp))
                    CaptureActions(
                        confidencePct = if (state.complex) 50 else parse.confidencePct,
                        noun = nounFor(parse),
                        escalationBase = "Send text to Munim",
                        onAdd = { onParsed(parse) },
                        onEscalate = { onSendToMunimText(state.typedText) },
                        onManual = onManual,
                    )
                } else if (state.typedText.isBlank()) {
                    Text(
                        "Type it like you'd say it — amounts, merchant, even Hinglish.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            CaptureMode.SPEAK -> {
                Box(
                    Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(72.dp).clip(CircleShape).background(colors.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(MicIcon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(34.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        state.permissionDenied -> "Voice capture uses your microphone on this device. " +
                            "Audio is transcribed locally (on-device where available) — it never leaves the phone."
                        state.listening -> state.partial.ifBlank { "Listening…" }
                        state.voiceParse != null -> "“${state.transcript}”"
                        else -> "Say the amount and what it was for, like “paanch sau sabzi par kharch kiye”."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                )
                state.voiceError?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(6.dp))
                }
                when {
                    state.permissionDenied -> Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EZButton(
                            "Allow microphone",
                            onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Open app settings") }
                        TextButton(onClick = onManual, modifier = Modifier.fillMaxWidth()) { Text("Add manually instead") }
                    }
                    state.listening -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton("Stop", onClick = viewModel::stopListening, modifier = Modifier.weight(1f))
                        GlassButton(
                            "Cancel",
                            onClick = { viewModel.cancelListening(); onDismiss() },
                            kind = GlassButtonKind.Secondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    state.voiceParse != null -> {
                        val parse = state.voiceParse!!
                        ParsePreview(parse)
                        Spacer(Modifier.height(8.dp))
                        CaptureActions(
                            confidencePct = parse.confidencePct,
                            noun = nounFor(parse),
                            escalationBase = "Send transcript to Munim",
                            onAdd = { onParsed(parse) },
                            onEscalate = { onSendToMunimText(state.transcript) },
                            onManual = onManual,
                        )
                    }
                    else -> EZButton(
                        "Start speaking",
                        onClick = {
                            if (permissionGranted) viewModel.startListening()
                            else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            CaptureMode.SCAN -> {
                val scanResult = state.scanResult
                if (scanResult == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EZButton(
                            "Take photo",
                            onClick = {
                                val dir = File(context.cacheDir, "scan_images").apply { mkdirs() }
                                val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                                cameraUri = uri
                                cameraLauncher.launch(uri)
                            },
                            enabled = !state.scanBusy,
                            modifier = Modifier.weight(1f),
                        )
                        EZButton(
                            "Choose image",
                            onClick = { galleryLauncher.launch("image/*") },
                            enabled = !state.scanBusy,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Receipts and payment screens are read on this device (OCR). " +
                            "The image only goes to Munim if you tap the send/enhance button.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.scanThumb?.let { thumb ->
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = "Scanned image",
                            modifier = Modifier.fillMaxWidth().height(140.dp).clip(MaterialTheme.shapes.medium),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    ScanPreview(scanResult)
                    state.enhancedNote?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    CaptureActions(
                        confidencePct = scanResult.confidencePct,
                        noun = "expense",
                        escalationBase = "Send image to Munim",
                        onAdd = { viewModel.stageScan(context) { ok -> if (ok) onStagedToInbox() } },
                        onEscalate = { viewModel.enhanceScan() },
                        onManual = onManual,
                        enabled = !state.scanBusy && !state.enhancing,
                        escalateLabelOverride = if (state.enhancing) "Enhancing…" else null,
                    )
                }
                state.scanProgress?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.scanError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun nounFor(parse: VoiceParse): String = when {
    parse.groupId != null -> "expense"
    parse.contactName != null -> "entry"
    else -> "transaction"
}

@Composable
private fun ParsePreview(parse: VoiceParse) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (parse.amountMissing) {
            Text(
                "Amount not heard — check the field in the next step",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Text(
                "Amount: ${formatCaptureAmount(parse.amount ?: 0.0)} · ${if (parse.direction == "in") "money in" else "money out"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        parse.merchant?.let { Text("For: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        parse.contactName?.let { Text("With: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        parse.groupName?.let { Text("Split in: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (parse.needsGroupPick) {
            Text("Split — pick the group in the review step", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        parse.categoryHint?.let { Text("Category: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        parse.date?.let { Text("Date: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun ScanPreview(result: ScanResult) {
    val parsed = result.parsed
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            "Amount: ${formatCaptureAmount(parsed.amount)} · ${if (parsed.direction == "credit") "money in" else "money out"}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        parsed.merchant?.let { Text("Merchant: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        result.dateIso?.let { Text("Date: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        parsed.categoryHint?.let { Text("Category: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/**
 * The §3.2 action area: identical button sizes at every confidence;
 * only the labels flip (Add / Add anyway / Send to Munim… / Enter manually).
 */
@Composable
private fun CaptureActions(
    confidencePct: Int,
    noun: String,
    escalationBase: String,
    onAdd: () -> Unit,
    onEscalate: () -> Unit,
    onManual: () -> Unit,
    enabled: Boolean = true,
    escalateLabelOverride: String? = null,
) {
    val labels = captureActionLabels(confidencePct, noun, escalationBase)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Local confidence $confidencePct%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EZButton(
            if (labels.escalationIsPrimary && escalateLabelOverride != null) escalateLabelOverride else labels.primary,
            onClick = { if (labels.escalationIsPrimary) onEscalate() else onAdd() },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        )
        GlassButton(
            labels.secondary,
            onClick = {
                when {
                    labels.secondary == "Enter manually" -> onManual()
                    labels.escalationIsPrimary -> onAdd()
                    else -> onEscalate()
                }
            },
            kind = GlassButtonKind.Secondary,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        )
    }
}
