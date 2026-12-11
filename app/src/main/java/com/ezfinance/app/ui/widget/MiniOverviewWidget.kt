package com.ezfinance.app.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.ColorFilter
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ezfinance.app.MainActivity
import com.ezfinance.app.R
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.flow.first

/** Mini overview widget (plan §3.3): primary-currency net worth + owed/owe, tap-through to Home, refresh button. */
class MiniOverviewWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = ThemeStore(context).preferences.first()
        val dark = widgetIsDark(context)
        val tokens = widgetTokens(prefs, widgetResolveDark(prefs, dark))
        val texts = runCatching { overviewTexts() }.getOrDefault(OverviewTexts("—", "—", "—"))
        provideContent {
            val glanceContext = LocalContext.current
            GlanceTheme(colors = widgetColorProviders(tokens)) {
                Box(
                    GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .clickable {
                            glanceContext.startActivity(
                                Intent(glanceContext, MainActivity::class.java),
                            )
                        }
                        .padding(14.dp),
                ) {
                    Column(GlanceModifier.fillMaxSize()) {
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Net worth",
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = GlanceModifier.defaultWeight(),
                            )
                            Box(
                                GlanceModifier
                                    .size(40.dp)
                                    .clickable(actionRunCallback<RefreshOverviewCallback>()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                                    contentDescription = "Refresh",
                                    modifier = GlanceModifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                                )
                            }
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            texts.netWorth,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(GlanceModifier.height(8.dp))
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(
                                "You are owed ${texts.owed}",
                                style = TextStyle(
                                    color = GlanceTheme.colors.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = GlanceModifier.defaultWeight(),
                            )
                            Text(
                                "You owe ${texts.owe}",
                                style = TextStyle(
                                    color = GlanceTheme.colors.error,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    private data class OverviewTexts(val netWorth: String, val owed: String, val owe: String)

    private suspend fun overviewTexts(): OverviewTexts {
        val snapshot = OverviewRepository().load().getOrThrow()
        val primary = snapshot.kpis.balanceByCurrency.entries.maxByOrNull { kotlin.math.abs(it.value) }
        val currency = primary?.key ?: return OverviewTexts("—", "—", "—")
        return OverviewTexts(
            netWorth = money(currency, primary.value),
            owed = snapshot.kpis.owedByCurrency[currency]?.let { money(currency, it) } ?: "—",
            owe = snapshot.kpis.oweByCurrency[currency]?.let { money(currency, it) } ?: "—",
        )
    }
}

class RefreshOverviewCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching { MiniOverviewWidget().updateAll(context) }
    }
}

class MiniOverviewReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniOverviewWidget()
}
