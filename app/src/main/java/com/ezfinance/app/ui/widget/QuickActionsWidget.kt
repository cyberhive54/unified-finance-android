package com.ezfinance.app.ui.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.ColorFilter
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ezfinance.app.R
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.flow.first

/** Quick-actions widget (plan §3.3): Add · Scan · Voice · Munim deep links + Detected badge. */
class QuickActionsWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = ThemeStore(context).preferences.first()
        val dark = widgetIsDark(context)
        val tokens = widgetTokens(prefs, widgetResolveDark(prefs, dark))
        val detected = runCatching { CaptureRepository().detectedCount() }.getOrDefault(0)
        provideContent {
            val glanceContext = LocalContext.current
            @Composable
            fun ActionCell(modifier: GlanceModifier, iconRes: Int, label: String, uri: String) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(glanceContext.packageName)
                Box(
                    modifier = modifier
                        .fillMaxHeight()
                        .background(GlanceTheme.colors.surfaceVariant)
                        .clickable { glanceContext.startActivity(intent) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            provider = ImageProvider(iconRes),
                            contentDescription = label,
                            modifier = GlanceModifier.size(22.dp),
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                        )
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            label,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
            GlanceTheme(colors = widgetColorProviders(tokens)) {
                Box(
                    GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(12.dp),
                ) {
                    Column(GlanceModifier.fillMaxSize()) {
                        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                            ActionCell(
                                GlanceModifier.defaultWeight(),
                                R.drawable.ic_shortcut_add, "Add", "ezfinance://add",
                            )
                            Spacer(GlanceModifier.size(8.dp))
                            ActionCell(
                                GlanceModifier.defaultWeight(),
                                R.drawable.ic_shortcut_scan, "Scan", "ezfinance://scan",
                            )
                        }
                        Spacer(GlanceModifier.height(8.dp))
                        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                            ActionCell(
                                GlanceModifier.defaultWeight(),
                                R.drawable.ic_shortcut_mic, "Voice", "ezfinance://voice",
                            )
                            Spacer(GlanceModifier.size(8.dp))
                            ActionCell(
                                GlanceModifier.defaultWeight(),
                                R.drawable.ic_shortcut_sparkle, "Munim", "ezfinance://munim",
                            )
                        }
                        if (detected > 0) {
                            Spacer(GlanceModifier.height(6.dp))
                            Text(
                                "$detected detected — review in Inbox",
                                style = TextStyle(
                                    color = GlanceTheme.colors.error,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = GlanceModifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

class QuickActionsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickActionsWidget()
}
