package com.ezfinance.app.ui.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.material3.ColorProviders
import com.ezfinance.app.ui.theme.EZColors
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.resolveDark

/** Resolve dark mode for a widget process from the configuration night mask. */
fun widgetIsDark(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

fun widgetTokens(prefs: ThemePreferences, isDark: Boolean): EZColors =
    PaletteTokens.get(prefs.palette, isDark, isDark && prefs.amoled)

/** Map our palette tokens onto Material3 Glance color roles (plan §3.3). */
fun widgetColorProviders(tokens: EZColors): androidx.glance.color.ColorProviders {
    val light = lightColorScheme(
        primary = tokens.accent,
        onPrimary = tokens.onAccent,
        background = tokens.bg,
        onBackground = tokens.text,
        surface = tokens.surface,
        onSurface = tokens.text,
        surfaceVariant = tokens.accentSoft,
        onSurfaceVariant = tokens.textMuted,
        outline = tokens.border,
        error = tokens.destructive,
        onError = Color.White,
    )
    val dark = darkColorScheme(
        primary = tokens.accent,
        onPrimary = tokens.onAccent,
        background = tokens.bg,
        onBackground = tokens.text,
        surface = tokens.surface,
        onSurface = tokens.text,
        surfaceVariant = tokens.accentSoft,
        onSurfaceVariant = tokens.textMuted,
        outline = tokens.border,
        error = tokens.destructive,
        onError = Color.White,
    )
    return ColorProviders(light, dark)
}

@Composable
fun WidgetGlanceTheme(tokens: EZColors, content: @Composable () -> Unit) {
    GlanceTheme(colors = widgetColorProviders(tokens)) { content() }
}

// Palette/mode resolution reuses the app's single source of truth.
fun widgetResolveDark(prefs: ThemePreferences, systemDark: Boolean): Boolean =
    resolveDark(prefs.mode, systemDark)
