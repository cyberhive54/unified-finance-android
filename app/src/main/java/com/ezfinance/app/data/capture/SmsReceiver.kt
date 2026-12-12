package com.ezfinance.app.data.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Live SMS capture: parses on arrival and enqueues on-device; nothing is
 * posted anywhere. Respects the Settings → AutoCapture live-SMS toggle.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = CapturePrefs(context.applicationContext).preferences.first()
                if (prefs.liveSmsEnabled) {
                    messages.forEach { message ->
                        val body = message.messageBody.orEmpty()
                        if (body.isNotBlank()) {
                            CaptureQueue.enqueue(
                                context.applicationContext,
                                QueuedCapture(
                                    source = "sms_live",
                                    sender = message.displayOriginatingAddress.orEmpty(),
                                    body = body,
                                    // Audit M13: SMS-native timestamp (delivery delays are
                                    // common); receive time only as fallback.
                                    timestampEpochMs = message.timestampMillis.takeIf { it > 0 }
                                        ?: System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
