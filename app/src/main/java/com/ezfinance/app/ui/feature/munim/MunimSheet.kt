package com.ezfinance.app.ui.feature.munim

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.ezfinance.app.ui.common.MicIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.ThemeStore
import com.kyant.shapes.Capsule

/** Munim chat sheet: conversation, tool cards, confirmation cards, input row. */
@Composable
fun MunimSheet(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onVoiceRequest: () -> Unit = {},
    pendingText: String? = null,
    onPendingTextConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: MunimViewModel = viewModel {
        MunimViewModel(MunimStore(context), ThemeStore(context))
    }
    val state by viewModel.uiState.collectAsState()
    androidx.compose.runtime.LaunchedEffect(pendingText) {
        if (pendingText != null) {
            viewModel.sendWithText(pendingText)
            onPendingTextConsumed()
        }
    }
    val colors = LocalAppColors.current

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
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                !state.enabled -> "Munim is off. Enable it and add your own provider key in Settings."
                !state.keyConfigured -> "No API key yet. Add one in Settings → Munim."
                else -> "Your provider receives the conversation and tool results. SMS/inbox text is never sent."
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        if (!state.enabled || !state.keyConfigured) {
            EZButton("Open Settings → Munim", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth())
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
                    is ChatLine.User -> Bubble(line.text, isUser = true)
                    is ChatLine.Assistant -> Bubble(line.text, isUser = false)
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
                                .clip(Capsule())
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent, Capsule())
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

        state.error?.let {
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onVoiceRequest, modifier = Modifier.size(48.dp)) {
                Icon(MicIcon, contentDescription = "Voice input", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.weight(1f)) {
                EZField("Ask Munim…", state.input, viewModel::onInputChange)
            }
            if (state.running) {
                GlassButton("Stop", onClick = viewModel::cancel, kind = GlassButtonKind.Secondary)
            } else {
                GlassButton(
                    "Send",
                    onClick = viewModel::send,
                    enabled = state.enabled && state.keyConfigured && state.input.isNotBlank(),
                )
            }
        }
    }
}

@Composable
private fun Bubble(text: String, isUser: Boolean) {
    val colors = LocalAppColors.current
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth(if (isUser) 0.82f else 0.94f)
                .clip(Capsule())
                .background(if (isUser) colors.accentSoft else MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, if (isUser) colors.accent else MaterialTheme.colorScheme.outlineVariant, Capsule())
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
