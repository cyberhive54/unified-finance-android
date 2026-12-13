package com.ezfinance.app.data.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ezfinance.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the SMS backfill run. Started via
 * `ContextCompat.startForegroundService` from the Inbox; keeps scanning with
 * the screen off / app backgrounded, and posts a live-progress notification
 * (X of Y • N found) with Pause/Cancel actions.
 *
 * Lifecycle honesty: force-stop or swipe-kill still stops the process (the
 * system allows no escape from that) — but every batch persists the exact
 * cursor, so reopening the app offers Resume from the precise next message.
 * There is deliberately no boot receiver (user decision): resume is offered
 * in-app instead of auto-starting after reboot.
 */
class BackfillService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** What the running job should persist when it is cancelled: "paused" or "cancelled". */
    @Volatile
    private var cancelIntent: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                cancelIntent = STATUS_PAUSED
                if (job?.isActive == true) job?.cancel() else stopSelf()
            }
            ACTION_CANCEL -> {
                cancelIntent = STATUS_CANCELLED
                if (job?.isActive == true) job?.cancel() else {
                    // No live run (already finished): abandon any paused remainder too.
                    scope.launch { CapturePrefs(applicationContext).clearBackfill() }
                    stopSelf()
                }
            }
            else -> startRun()
        }
        return START_NOT_STICKY
    }

    private fun startRun() {
        if (job?.isActive == true) return
        cancelIntent = null
        ensureChannel()
        val seed = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("Scanning SMS inbox")
            .setContentText("Starting…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        startForegroundCompat(seed)
        isRunningNow = true
        job = scope.launch {
            val prefs = CapturePrefs(applicationContext)
            try {
                BackfillEngine(applicationContext).run { state ->
                    notifyProgress(state)
                }
            } catch (e: Throwable) {
                if (e.isCancellation()) {
                    when (cancelIntent) {
                        STATUS_PAUSED -> {
                            val current = prefs.preferences.first().backfill
                            if (current.status == "running") {
                                prefs.saveBackfill(
                                    current.copy(
                                        status = STATUS_PAUSED,
                                        updatedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                        STATUS_CANCELLED -> prefs.clearBackfill()
                        else -> {
                            // Destroyed without an explicit pause/cancel intent:
                            // leave the last persisted batch; UI shows Resume.
                            val current = prefs.preferences.first().backfill
                            if (current.status == "running") {
                                prefs.saveBackfill(
                                    current.copy(
                                        status = "interrupted",
                                        updatedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    val current = prefs.preferences.first().backfill
                    prefs.saveBackfill(
                        current.copy(status = "failed", updatedAtMs = System.currentTimeMillis()),
                    )
                }
            } finally {
                isRunningNow = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Best effort: mark interrupted so the next launch offers Resume even
        // if the process dies before the job's cancellation handler runs.
        // Batch saves (every 25 SMS) already persist the exact cursor.
        if (job?.isActive == true && cancelIntent == null) {
            scope.launch {
                val prefs = CapturePrefs(applicationContext)
                val current = prefs.preferences.first().backfill
                if (current.status == "running") {
                    prefs.saveBackfill(
                        current.copy(status = "interrupted", updatedAtMs = System.currentTimeMillis()),
                    )
                }
                job?.cancel()
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isRunningNow = false
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        // minSdk 31 > Q, so the typed overload always applies.
        startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "SMS scan",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = "Live progress while EZfinance scans your SMS inbox for payments" },
            )
        }
    }

    private fun notifyProgress(state: BackfillRunState) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIF_ID, buildNotification(state))
    }

    private fun buildNotification(state: BackfillRunState): Notification {
        val total = state.totalCount
        val text = if (total > 0) {
            "${state.scannedCount} of $total messages • ${state.percent}% • ${state.foundCount} found"
        } else {
            "Counting messages…"
        }
        val openInbox = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ShareActivity.EXTRA_OPEN_INBOX, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("Scanning SMS inbox")
            .setContentText(text)
            .setContentIntent(openInbox)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (total > 0) {
            builder.setProgress(total, state.scannedCount, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        builder.addAction(
            android.R.drawable.ic_media_pause,
            "Pause",
            servicePendingIntent(ACTION_PAUSE, 1),
        )
        builder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Cancel",
            servicePendingIntent(ACTION_CANCEL, 2),
        )
        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, BackfillService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val CHANNEL_ID = "sms_backfill"
        const val NOTIF_ID = 4211
        const val ACTION_PAUSE = "com.ezfinance.app.action.BACKFILL_PAUSE"
        const val ACTION_CANCEL = "com.ezfinance.app.action.BACKFILL_CANCEL"
        const val STATUS_PAUSED = "paused"
        const val STATUS_CANCELLED = "cancelled"

        /** Process-local liveness so the UI can tell "running" from stale-persisted running. */
        @Volatile
        var isRunningNow: Boolean = false
            private set

        fun startIntent(context: android.content.Context): Intent =
            Intent(context, BackfillService::class.java)

        fun actionIntent(context: android.content.Context, action: String): Intent =
            Intent(context, BackfillService::class.java).setAction(action)
    }
}
