package com.ezfinance.app.ui.feature.munim

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.capture.VoiceRecognizer
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.munim.RichBlock
import com.ezfinance.app.data.munim.parseRichText
import com.ezfinance.app.ui.common.CameraIcon
import com.ezfinance.app.ui.common.ClipIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.common.SendArrowIcon
import com.ezfinance.app.ui.common.StopIcon
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.ThemeStore
import com.kyant.shapes.Capsule
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Munim chat sheet: conversation, tool cards, confirmation cards, typing bar. */
@Composable
fun MunimSheet(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onVoiceRequest: () -> Unit = {},
    pendingText: String? = null,
    onPendingTextConsumed: () -> Unit = {},
    onOpenCapture: (com.ezfinance.app.ui.feature.capture.QuickAddIntent) -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: MunimViewModel = viewModel {
        MunimViewModel(
            MunimStore(context),
            ThemeStore(context),
            recognizer = VoiceRecognizer(context.applicationContext),
        )
    }
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(pendingText) {
        if (pendingText != null) {
            viewModel.sendWithText(pendingText)
            onPendingTextConsumed()
        }
    }
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraUri?.let { viewModel.attachFromUri(context, it) }
    }
    val clipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { viewModel.attachFromUri(context, it) }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startListening() else viewModel.onVoicePermissionDenied()
    }

    fun startVoice() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.startListening() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val sendMode = state.listening.not() && (state.input.isNotBlank() || state.attachments.isNotEmpty())
    val barMode = when {
        state.running -> BarMode.Stop
        state.listening -> BarMode.Stop
        sendMode -> BarMode.Send
        else -> BarMode.Mic
    }
    fun onMainButton() {
        when (barMode) {
            BarMode.Stop -> if (state.running) viewModel.cancel() else viewModel.stopListening()
            BarMode.Send -> if (state.enabled && state.keyConfigured) viewModel.send() else onOpenSettings()
            BarMode.Mic -> startVoice()
        }
    }

    Column(modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Munim",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss, modifier = Modifier.padding(0.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close Munim")
            }
        }
        Spacer(Modifier.height(2.dp))
        // Stacked (device-verified fix): chip full-width row, subtitle below —
        // side-by-side squeezed the subtitle into a word-per-line column.
        val connected = state.enabled && state.keyConfigured
        Box(
            Modifier
                .clip(Capsule())
                .background(if (connected) colors.accentSoft else MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    1.dp,
                    if (connected) colors.accent else MaterialTheme.colorScheme.outlineVariant,
                    Capsule(),
                )
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                when {
                    !state.enabled -> "Munim is off"
                    !state.keyConfigured -> "Local only · no key"
                    else -> "Connected · ${state.connectedLabel ?: "provider"}"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (connected) colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                !state.enabled -> "Enable it and add your own provider key in Settings."
                !state.keyConfigured -> "Chat needs a key — local capture below still works."
                else -> "Your provider receives the conversation and tool results. SMS/inbox text is never sent."
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))

        if (!state.enabled || !state.keyConfigured) {
            EZButton("Open Settings → Munim", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            // Plan C4: keyless sheet still captures locally via CaptureSheet.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    "Voice add",
                    onClick = { onOpenCapture(com.ezfinance.app.ui.feature.capture.QuickAddIntent.VOICE) },
                    kind = GlassButtonKind.Secondary,
                    modifier = Modifier.weight(1f),
                )
                GlassButton(
                    "Scan",
                    onClick = { onOpenCapture(com.ezfinance.app.ui.feature.capture.QuickAddIntent.SCAN) },
                    kind = GlassButtonKind.Secondary,
                    modifier = Modifier.weight(1f),
                )
                GlassButton(
                    "New transaction",
                    onClick = { onOpenCapture(com.ezfinance.app.ui.feature.capture.QuickAddIntent.NONE) },
                    kind = GlassButtonKind.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.lines, key = { line ->
                when (line) {
                    is ChatLine.User -> "u-${line.hashCode()}"
                    is ChatLine.Assistant -> "a-${line.hashCode()}"
                    is ChatLine.ToolCard -> "t-${line.callId}"
                    is ChatLine.ConfirmCard -> "c-${line.action.id}"
                    is ChatLine.Note -> "n-${line.hashCode()}"
                }
            }) { line ->
                when (line) {
                    is ChatLine.User -> UserBubble(line)
                    is ChatLine.Assistant -> AssistantBubble(line)
                    is ChatLine.ToolCard -> Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(Capsule())
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            "${line.name} · ${line.status}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is ChatLine.ConfirmCard -> {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent, RoundedCornerShape(18.dp))
                                .padding(12.dp),
                        ) {
                            Text(
                                line.action.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            line.action.diffLines.forEach { diff ->
                                Text(
                                    diff,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Status: ${line.state}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (line.state == "pending") {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassButton(
                                        "Approve",
                                        onClick = { viewModel.approve(line.action.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    GlassButton(
                                        "Reject",
                                        onClick = { viewModel.reject(line.action.id) },
                                        kind = GlassButtonKind.Secondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                    is ChatLine.Note -> Text(
                        line.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state.needsSetup) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Munim chat needs a provider key. Local capture (voice, scan, typing) works without one — use the quick actions above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                EZButton("Add key in Settings → Munim", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
        }
        state.error?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(6.dp))
        }
        state.voiceError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(6.dp))
        }
        state.lastUndo?.let { undo ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.undoLabel ?: "Done",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                GlassButton("Undo", onClick = viewModel::undoLast, enabled = !state.running)
            }
            Spacer(Modifier.height(6.dp))
        }
        if (state.tokenEstimate > 0) {
            Text(
                "≈ ${state.tokenEstimate} tokens this conversation",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }

        if (state.attachments.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.attachments.forEach { att ->
                    Row(
                        Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                            .padding(6.dp)
                            .widthIn(max = 200.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (att.isImage && att.bitmap != null) {
                            Image(
                                bitmap = att.bitmap.asImageBitmap(),
                                contentDescription = att.name,
                                modifier = Modifier.size(34.dp).clip(MaterialTheme.shapes.small),
                            )
                        } else {
                            Icon(
                                ClipIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(
                                att.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (att.estimateTokens > 0) "${att.sizeLabel} · ~${att.estimateTokens} tok" else att.sizeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.removeAttachment(att.id) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(Capsule())
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule())
                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = state.input,
                    onValueChange = viewModel::onInputChange,
                    modifier = Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { inner ->
                        Box {
                            if (state.input.isEmpty()) {
                                Text(
                                    "Ask Munim…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
                IconButton(
                    onClick = {
                        clipLauncher.launch(
                            arrayOf(
                                "image/*", "text/plain", "text/csv", "text/markdown", "application/json", "application/pdf",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "application/vnd.ms-excel",
                            ),
                        )
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(ClipIcon, contentDescription = "Attach file or photo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(
                    onClick = {
                        val dir = File(context.cacheDir, "munim_capture").apply { mkdirs() }
                        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                        cameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(CameraIcon, contentDescription = "Capture photo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(Capsule())
                    .background(
                        if (barMode == BarMode.Mic) MaterialTheme.colorScheme.surfaceVariant else colors.accent,
                    )
                    .border(
                        1.dp,
                        if (barMode == BarMode.Mic) MaterialTheme.colorScheme.outlineVariant else colors.accent,
                        Capsule(),
                    )
                    .clickable { onMainButton() },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = barMode,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.5f)) togetherWith
                                (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.5f))
                        }
                    },
                    label = "munim-bar-button",
                ) { mode ->
                    val tint = if (mode == BarMode.Mic) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    when (mode) {
                        BarMode.Mic -> Icon(MicIcon, contentDescription = "Speak", tint = tint, modifier = Modifier.size(22.dp))
                        BarMode.Stop -> Icon(StopIcon, contentDescription = if (state.running) "Stop" else "Stop listening", tint = tint, modifier = Modifier.size(20.dp))
                        BarMode.Send -> Icon(SendArrowIcon, contentDescription = "Send", tint = tint, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

private enum class BarMode { Mic, Stop, Send }

private fun fmtTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

@Composable
private fun MetaLine(text: String, isUser: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun UserBubble(line: ChatLine.User) {
    val colors = LocalAppColors.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .widthIn(max = 296.dp)
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.accentSoft)
                .border(1.dp, colors.accent, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column {
                if (line.attachments.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        line.attachments.forEach { att ->
                            if (att.isImage && att.bitmap != null) {
                                Image(
                                    bitmap = att.bitmap.asImageBitmap(),
                                    contentDescription = att.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 96.dp, height = 72.dp).clip(MaterialTheme.shapes.small),
                                )
                            } else {
                                Row(
                                    Modifier
                                        .clip(Capsule())
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(ClipIcon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        att.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 150.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (line.text.isNotBlank()) {
                    Text(
                        line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        MetaLine(fmtTime(line.ts), isUser = true)
    }
}

@Composable
private fun AssistantBubble(line: ChatLine.Assistant) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        Box(
            Modifier
                .widthIn(max = 332.dp)
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            RichBody(line.text)
        }
        val meta = buildString {
            append(fmtTime(line.ts))
            val usage = line.usage
            if (usage != null) {
                append(" · ${usage.resolvedTotal() ?: "–"} tok · in ${usage.inputTokens ?: "–"} · out ${usage.outputTokens ?: "–"}")
            } else {
                append(" · ~${maxOf(1, line.text.length / 4)} tok")
            }
            line.model?.let { append(" · $it") }
        }
        MetaLine(meta, isUser = false)
    }
}

@Composable
private fun RichBody(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        parseRichText(text).forEach { block ->
            when (block) {
                is RichBlock.Paragraph -> Text(
                    inlineAnnotated(block.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is RichBlock.Heading -> Text(
                    inlineAnnotated(block.text),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is RichBlock.Bullets -> Column {
                    block.items.forEach { item ->
                        Row {
                            Text("•  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(inlineAnnotated(item), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is RichBlock.Ordered -> Column {
                    block.items.forEachIndexed { index, item ->
                        Row {
                            Text("${index + 1}.  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(inlineAnnotated(item), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is RichBlock.Quote -> Text(
                    inlineAnnotated(block.text),
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
                is RichBlock.Code -> Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surface)
                        .horizontalScroll(rememberScrollState())
                        .padding(8.dp),
                ) {
                    Text(
                        block.text,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                is RichBlock.Table -> Column(Modifier.fillMaxWidth()) {
                    // Cells share the bubble width (device-verified fix: the old
                    // min-width + h-scroll table clipped mid-cell inside the bubble).
                    val cols = block.headers.size.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth()) {
                        block.headers.forEach { header ->
                            Text(
                                inlineAnnotated(header),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f).padding(horizontal = 5.dp, vertical = 3.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    block.rows.forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            (0 until cols).forEach { index ->
                                Text(
                                    inlineAnnotated(row.getOrElse(index) { "" }),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).padding(horizontal = 5.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Inline `**bold**` and `` `code` `` over an AnnotatedString (native text — no markup injection). */
private fun inlineAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    val regex = Regex("""\*\*(.+?)\*\*|`([^`]+)`""")
    var last = 0
    regex.findAll(text).forEach { match ->
        if (match.range.first > last) append(text.substring(last, match.range.first))
        val bold = match.groupValues[1]
        val code = match.groupValues[2]
        if (code.isNotEmpty()) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x22000000))) { append(code) }
        } else {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
        }
        last = match.range.last + 1
    }
    if (last < text.length) append(text.substring(last))
}
