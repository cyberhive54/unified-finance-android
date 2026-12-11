package com.ezfinance.app.data.capture

import android.content.Context
import android.content.Intent
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/** Device-locale-first recognition language (plan §1.3): e.g. en-IN / hi-IN from the phone locale. */
fun resolveVoiceLanguage(locale: Locale = Locale.getDefault()): String =
    locale.toLanguageTag().takeIf { it.isNotBlank() && it != "und" } ?: "en-IN"

/** User-facing copy for SpeechRecognizer error codes (android.speech.SpeechRecognizer constants). */
fun voiceErrorMessage(code: Int): String = when (code) {
    SpeechRecognizer.ERROR_NO_MATCH,
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
    -> "Didn't catch that — tap to try again"
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Speech language isn't downloaded on this device yet."
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "This device's recognizer doesn't support your language."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice add."
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
    SpeechRecognizer.ERROR_SERVER,
    -> "Speech service is unavailable right now."
    SpeechRecognizer.ERROR_AUDIO -> "Microphone error — tap to try again"
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer is busy — tap to try again"
    else -> "Couldn't understand that — tap to try again"
}

/**
 * Thin wrapper over the platform SpeechRecognizer (no API key, no dependency).
 * Patterns per official API reference: main-thread calls only, destroy() when done,
 * on-device recognizer when available (API 31+), partial results for live transcript.
 * Source: https://developer.android.com/reference/android/speech/SpeechRecognizer
 */
class VoiceRecognizer(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(context) &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false) ||
            SpeechRecognizer.isRecognitionAvailable(context)
    }.getOrDefault(false)

    fun onDeviceAvailable(): Boolean =
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    fun start(
        language: String = resolveVoiceLanguage(),
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (Int) -> Unit,
    ) {
        destroy()
        val onDevice = runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }
            .getOrDefault(false)
        val created = runCatching {
            if (onDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrElse {
            onError(SpeechRecognizer.ERROR_CLIENT)
            return
        }
        recognizer = created
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) = onError(error)
            override fun onResults(results: android.os.Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isBlank()) onError(SpeechRecognizer.ERROR_NO_MATCH) else onFinal(text)
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {
                partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let(onPartial)
            }
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (onDevice) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        runCatching { created.startListening(intent) }
            .onFailure { onError(SpeechRecognizer.ERROR_CLIENT) }
    }

    fun stop() {
        runCatching { recognizer?.stopListening() }
    }

    fun cancel() {
        runCatching { recognizer?.cancel() }
    }

    fun destroy() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }
}
