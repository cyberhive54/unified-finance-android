package com.ezfinance.app.ui.feature.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.capture.GroupRef
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.capture.captureActionLabels
import com.ezfinance.app.data.capture.VoiceRecognizer
import com.ezfinance.app.data.capture.parseVoice
import com.ezfinance.app.data.capture.voiceErrorMessage
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VoiceMode { LOCAL, TO_MUNIM }

enum class VoicePhase { Idle, Listening, Processing, Done, Error }

data class VoiceUiState(
    val phase: VoicePhase = VoicePhase.Idle,
    val partial: String = "",
    val transcript: String = "",
    val parse: VoiceParse? = null,
    val error: String? = null,
    val unavailable: Boolean = false,
    val permissionDenied: Boolean = false,
)

class VoiceViewModel(
    private val recognizer: VoiceRecognizer,
    private val contactsRepository: ContactsRepository = ContactsRepository(),
    private val groupsRepository: GroupsRepository = GroupsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private var contactNames: List<String> = emptyList()
    private var groupRefs: List<GroupRef> = emptyList()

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

    fun markPermissionDenied() {
        _uiState.update { it.copy(phase = VoicePhase.Error, permissionDenied = true, error = null) }
    }

    fun startListening() {
        if (!recognizer.isAvailable()) {
            _uiState.update {
                it.copy(
                    phase = VoicePhase.Error,
                    unavailable = true,
                    permissionDenied = false,
                    error = "Speech recognition isn't available on this device. Add this one manually instead.",
                )
            }
            return
        }
        _uiState.update {
            it.copy(phase = VoicePhase.Listening, partial = "", error = null, unavailable = false, permissionDenied = false)
        }
        recognizer.start(
            onPartial = { text -> _uiState.update { it.copy(partial = text) } },
            onFinal = { text ->
                _uiState.update { it.copy(phase = VoicePhase.Processing, transcript = text, partial = "") }
                val parsed = parseVoice(text, contactNames, groupRefs)
                _uiState.update { it.copy(phase = VoicePhase.Done, parse = parsed) }
            },
            onError = { code ->
                _uiState.update {
                    it.copy(
                        phase = VoicePhase.Error,
                        error = voiceErrorMessage(code),
                        partial = "",
                    )
                }
            },
        )
    }

    fun stopListening() {
        recognizer.stop()
    }

    fun cancelListening() {
        recognizer.cancel()
        recognizer.destroy()
        _uiState.update { VoiceUiState(permissionDenied = it.permissionDenied) }
    }

    override fun onCleared() {
        recognizer.destroy()
        super.onCleared()
    }
}

/**
 * Listening sheet (plan §1.2): pulsing ring, live partial transcript, Stop/Cancel,
 * graceful error + permission-rationale states. Final transcripts parse locally
 * (or go to Munim chat in TO_MUNIM mode); nothing writes without the review drawer.
 */
@Composable
fun VoiceSheet(
    mode: VoiceMode,
    onParsed: (VoiceParse) -> Unit,
    onTranscriptForMunim: (String) -> Unit,
    onManualAdd: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: VoiceViewModel = viewModel {
        VoiceViewModel(VoiceRecognizer(context.applicationContext))
    }
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionGranted = granted
        if (granted) viewModel.startListening() else viewModel.markPermissionDenied()
    }

    LaunchedEffect(Unit) {
        if (permissionGranted) viewModel.startListening() else viewModel.markPermissionDenied()
    }
    // TO_MUNIM hands the transcript straight to chat. LOCAL stops at the
    // confidence review below (plan C1): Add routes to the review drawer,
    // escalation sends this transcript to Munim — labels only, same sizes.
    LaunchedEffect(state.phase, state.parse, state.transcript) {
        if (state.phase == VoicePhase.Done && mode == VoiceMode.TO_MUNIM) {
            if (state.transcript.isNotBlank()) onTranscriptForMunim(state.transcript)
        }
    }

    val infinite = rememberInfiniteTransition(label = "voice-pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "voice-pulse-scale",
    )

    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (mode == VoiceMode.TO_MUNIM) "Ask Munim by voice" else "Voice add",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    viewModel.cancelListening()
                    onDismiss()
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel voice add")
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(contentAlignment = Alignment.Center) {
            if (state.phase == VoicePhase.Listening && !reduceMotion) {
                Box(
                    Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .border(2.dp, colors.accent.copy(alpha = 0.55f), CircleShape)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        },
                )
            }
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    MicIcon,
                    contentDescription = null,
                    tint = colors.accentStrong,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
            when {
                state.permissionDenied -> Text(
                    "Voice add works with your microphone on this device. Audio is transcribed by the device recognizer " +
                        "(on-device where available) — EZfinance servers never receive audio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                state.phase == VoicePhase.Listening -> Text(
                    state.partial.ifBlank { "Listening…" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                state.phase == VoicePhase.Processing -> Text(
                    "Got it — preparing your entry…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                state.phase == VoicePhase.Error -> Text(
                    state.error.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                state.phase == VoicePhase.Done -> Text(
                    "“${state.transcript}”",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                else -> Text(
                    "Say the amount and what it was for, like “paanch sau sabzi par kharch kiye”.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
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
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + context.packageName),
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Open app settings") }
                TextButton(onClick = onManualAdd, modifier = Modifier.fillMaxWidth()) { Text("Add manually instead") }
            }
            state.phase == VoicePhase.Listening -> Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassButton(
                    "Stop",
                    onClick = viewModel::stopListening,
                    modifier = Modifier.weight(1f),
                )
                GlassButton(
                    "Cancel",
                    onClick = {
                        viewModel.cancelListening()
                        onDismiss()
                    },
                    kind = GlassButtonKind.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
            state.phase == VoicePhase.Done && state.parse != null -> {
                val parse = state.parse!!
                val noun = when {
                    parse.groupId != null -> "expense"
                    parse.contactName != null -> "entry"
                    else -> "transaction"
                }
                val labels = captureActionLabels(parse.confidencePct, noun, "Send transcript to Munim")
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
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
                    parse.merchant?.let {
                        Text("For: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    parse.contactName?.let {
                        Text("With: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    parse.groupName?.let {
                        Text("Split in: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (parse.needsGroupPick) {
                        Text(
                            "Split — pick the group in the review step",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    parse.categoryHint?.let {
                        Text("Category: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "Local confidence ${parse.confidencePct}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    EZButton(
                        labels.primary,
                        onClick = {
                            if (labels.escalationIsPrimary) onTranscriptForMunim(state.transcript) else onParsed(parse)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                    GlassButton(
                        labels.secondary,
                        onClick = {
                            if (labels.escalationIsPrimary) onParsed(parse) else onTranscriptForMunim(state.transcript)
                        },
                        kind = GlassButtonKind.Secondary,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    )
                }
            }
            state.phase == VoicePhase.Error -> Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!state.unavailable) {
                    EZButton(
                        "Try again",
                        onClick = {
                            if (permissionGranted) viewModel.startListening()
                            else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TextButton(onClick = onManualAdd, modifier = Modifier.fillMaxWidth()) {
                    Text("Add manually instead")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Whole-number amounts read cleaner in previews ("640", not "640.00"). */
internal fun formatCaptureAmount(amount: Double): String =
    if (amount % 1.0 == 0.0) amount.toInt().toString() else "%.2f".format(amount)
