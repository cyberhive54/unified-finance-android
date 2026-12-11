package com.ezfinance.app.ui.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Central widget refresh (plan §3.3): called on navigation/theme changes by the
 * scaffold; widgets also refresh via updatePeriodMillis (30 min). Failures are
 * swallowed — a widget refresh must never break the write/navigation path.
 */
object WidgetUpdater {

    private val scope = CoroutineScope(Dispatchers.IO)

    fun refreshAllAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch { updateAll(appContext) }
    }

    suspend fun updateAll(context: Context) {
        runCatching { QuickActionsWidget().updateAll(context) }
        runCatching { MiniOverviewWidget().updateAll(context) }
    }
}
