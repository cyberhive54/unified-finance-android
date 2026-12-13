package com.ezfinance.app.ui.common

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ezfinance.app.ui.theme.LocalSoundErrorEnabled
import com.ezfinance.app.ui.theme.LocalSoundSuccessEnabled
import com.ezfinance.app.ui.theme.LocalSoundsEnabled

enum class FeedbackSound { Success, Error, Tick }

/**
 * Phase 2 gating policy (pure, unit-tested): Tick needs the sounds master;
 * Success additionally needs soundSuccess; Error additionally needs soundError.
 * Previews in Sound & Haptics bypass this on purpose via [SoundFeedback.play].
 */
fun shouldPlayFeedbackSound(
    kind: FeedbackSound,
    soundsEnabled: Boolean,
    soundSuccessEnabled: Boolean,
    soundErrorEnabled: Boolean,
): Boolean = soundsEnabled && when (kind) {
    FeedbackSound.Tick -> true
    FeedbackSound.Success -> soundSuccessEnabled
    FeedbackSound.Error -> soundErrorEnabled
}

/** Gated sound player bound to the current Sound & Haptics prefs. */
@Composable
fun rememberFeedbackSound(): (FeedbackSound) -> Unit {
    val soundsOn = LocalSoundsEnabled.current
    val successOn = LocalSoundSuccessEnabled.current
    val errorOn = LocalSoundErrorEnabled.current
    return remember(soundsOn, successOn, errorOn) {
        { kind: FeedbackSound ->
            if (shouldPlayFeedbackSound(kind, soundsOn, successOn, errorOn)) {
                SoundFeedback.play(kind)
            }
        }
    }
}

/**
 * Device tones for Settings → Sound & Haptics. No audio assets: a single lazy
 * [ToneGenerator] plays system tones. Callers gate on the Local* prefs first
 * (master + per-kind), so this object never decides policy — it only plays.
 * Harmony rule (apple-design): fire on the same frame as the visual change;
 * call sites invoke from the commit handler, not from a delayed effect.
 */
object SoundFeedback {
    @Volatile
    private var generator: ToneGenerator? = null

    private fun tone(): ToneGenerator? = generator ?: synchronized(this) {
        generator ?: runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
        }.getOrNull().also { generator = it }
    }

    fun play(kind: FeedbackSound) {
        val tone = tone() ?: return
        val type = when (kind) {
            FeedbackSound.Success -> ToneGenerator.TONE_PROP_ACK
            FeedbackSound.Error -> ToneGenerator.TONE_PROP_NACK
            FeedbackSound.Tick -> ToneGenerator.TONE_PROP_BEEP
        }
        runCatching { tone.startTone(type, 160) }
    }

    fun success(context: Context) = play(FeedbackSound.Success)
    fun error(context: Context) = play(FeedbackSound.Error)
    fun tick(context: Context) = play(FeedbackSound.Tick)
}
