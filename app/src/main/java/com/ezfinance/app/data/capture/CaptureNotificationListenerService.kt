package com.ezfinance.app.data.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Notification-listener capture for bank/UPI/wallet app notifications
 * (no SMS permission needed for these). Only payment-looking text is queued:
 * it must contain a currency amount and a payment verb, or parse at all.
 * Respects the Settings → AutoCapture notification toggle.
 */
class CaptureNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = listOf(title, text, bigText).filter { it.isNotBlank() }.joinToString(" ")
        if (body.isBlank()) return
        val looksLikePayment = Regex("""(Rs\.?|INR|₹)""").containsMatchIn(body) &&
            ParserRegistry.parse(sbn.packageName, body)?.direction?.isNotBlank() == true
        if (!looksLikePayment) return
        CoroutineScope(Dispatchers.IO).launch {
            val prefs = CapturePrefs(applicationContext).preferences.first()
            if (prefs.notificationListenerEnabled) {
                CaptureQueue.enqueue(
                    applicationContext,
                    QueuedCapture(
                        source = "notification",
                        sender = sbn.packageName,
                        body = body,
                        timestampEpochMs = sbn.postTime,
                    ),
                )
            }
        }
    }
}
