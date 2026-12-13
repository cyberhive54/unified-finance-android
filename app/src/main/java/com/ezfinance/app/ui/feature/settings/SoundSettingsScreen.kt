package com.ezfinance.app.ui.feature.settings

import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.SoundFeedback
import com.ezfinance.app.ui.theme.LocalHapticsEnabled

/** Sound & Haptics sub-screen (Settings redesign): master gates + per-kind tones, all live. */
@Composable
fun SoundSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val prefs = state.theme
    val context = LocalContext.current
    val hapticsNow = LocalHapticsEnabled.current
    val vibrator = remember {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?: context.getSystemService(Vibrator::class.java)
    }

    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Text(
                    "Haptics",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "A short vibration on press, toggle and long-press — everywhere, including the dock and sheets. One standard strength; there is no intensity setting.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    "Haptics",
                    prefs.hapticsEnabled,
                    subtitle = "Press, toggle and long-press feedback everywhere",
                ) { viewModel.setHapticsEnabled(it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pressable(onClick = {
                        if (hapticsNow) {
                            vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                        }
                    }) {
                        ChipLabel("Test haptic")
                    }
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(
                        if (hapticsNow) "You should feel one heavy click." else "Haptics are off — turn them on to feel the test.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            SettingsInsetCard {
                Text(
                    "Sounds",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Short device tones only on meaningful moments: a save completing, or something going wrong. Presses stay silent unless haptics cover them.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Sounds", prefs.soundsEnabled) { viewModel.setSoundsEnabled(it) }
                ColumnEnabled(prefs.soundsEnabled) {
                    ToggleRow("On success", prefs.soundSuccessEnabled) {
                        viewModel.setSoundSuccessEnabled(it)
                    }
                    ToggleRow("On error", prefs.soundErrorEnabled) { viewModel.setSoundErrorEnabled(it) }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pressable(onClick = { SoundFeedback.play(FeedbackSound.Success) }) {
                        ChipLabel("Preview success")
                    }
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Pressable(onClick = { SoundFeedback.play(FeedbackSound.Error) }) {
                        ChipLabel("Preview error")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Previews always play so you can judge them before switching sounds on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ColumnEnabled(enabled: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.alpha(if (enabled) 1f else 0.45f)) { content() }
}

@Composable
private fun ChipLabel(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
