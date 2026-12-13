package com.ezfinance.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * App-owned colors that have no Material role (DESIGN.md §2 semantic tokens).
 * Static is correct here: tokens change only on a theme switch and are read in
 * many places, so a switch invalidates the subtree once instead of subscribing
 * hundreds of readers.
 */
@Immutable
data class AppColors(
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val glass: Color,
    val onGlass: Color,
    val chartSecondary: Color,
    val success: Color,
    val warning: Color,
    val destructive: Color,
    val shimmerBase: Color,
    val shimmerLine: Color,
)

val LocalAppColors = staticCompositionLocalOf { appColors(PaletteTokens.forestLight) }

/** Glass paint preferences (Settings → Glass). Paint only — never geometry (flat-twin rule). */
@Immutable
data class GlassPrefs(
    val refraction: Boolean = true,
    val blurPct: Int = 100,
    val rimDp: Float = 2f,
    val tintPct: Int = 100,
)

/** The shipped recipe (Phase 4): sheets/dialogs/popups are pinned to this, dock + header chrome follow user prefs. */
val StandardGlassPrefs = GlassPrefs()

fun ThemePreferences.toGlassPrefs(): GlassPrefs = GlassPrefs(
    refraction = glassRefraction,
    blurPct = glassBlurPct,
    rimDp = glassRimDp,
    tintPct = glassTintPct,
)

val LocalGlassPrefs = staticCompositionLocalOf { GlassPrefs() }

/** Sound & haptics master gates (Settings → Sound & Haptics). Defaults match ThemePreferences. */
val LocalHapticsEnabled = staticCompositionLocalOf { true }
val LocalSoundsEnabled = staticCompositionLocalOf { true }
val LocalSoundSuccessEnabled = staticCompositionLocalOf { true }
val LocalSoundErrorEnabled = staticCompositionLocalOf { true }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalReduceTransparency = staticCompositionLocalOf { false }

private fun appColors(t: EZColors) = AppColors(
    accent = t.accent,
    accentStrong = t.accentStrong,
    accentSoft = t.accentSoft,
    glass = t.glass,
    onGlass = t.text,
    chartSecondary = t.chartSecondary ?: t.accent,
    success = t.success,
    warning = t.warning,
    destructive = t.destructive,
    shimmerBase = t.accentSoft,
    shimmerLine = t.border,
)

private fun scheme(t: EZColors, dark: Boolean): ColorScheme {
    val onAccent = t.onAccent
    return if (dark) {
        darkColorScheme(
            primary = t.accent,
            onPrimary = onAccent,
            primaryContainer = t.accentSoft,
            onPrimaryContainer = t.text,
            secondary = t.accent,
            onSecondary = onAccent,
            secondaryContainer = t.accentSoft,
            onSecondaryContainer = t.text,
            tertiary = t.chartSecondary ?: t.accent,
            onTertiary = onAccent,
            tertiaryContainer = t.accentSoft,
            onTertiaryContainer = t.text,
            error = t.destructive,
            onError = t.bg,
            errorContainer = t.accentSoft,
            onErrorContainer = t.text,
            background = t.bg,
            onBackground = t.text,
            surface = t.surface,
            onSurface = t.text,
            surfaceVariant = t.accentSoft,
            onSurfaceVariant = t.textMuted,
            outline = t.border,
            outlineVariant = t.border,
        )
    } else {
        lightColorScheme(
            primary = t.accent,
            onPrimary = onAccent,
            primaryContainer = t.accentSoft,
            onPrimaryContainer = t.text,
            secondary = t.accent,
            onSecondary = onAccent,
            secondaryContainer = t.accentSoft,
            onSecondaryContainer = t.text,
            tertiary = t.chartSecondary ?: t.accent,
            onTertiary = onAccent,
            tertiaryContainer = t.accentSoft,
            onTertiaryContainer = t.text,
            error = t.destructive,
            onError = Color.White,
            errorContainer = t.accentSoft,
            onErrorContainer = t.text,
            background = t.bg,
            onBackground = t.text,
            surface = t.surface,
            onSurface = t.text,
            surfaceVariant = t.accentSoft,
            onSurfaceVariant = t.textMuted,
            outline = t.border,
            outlineVariant = t.border,
        )
    }
}

/** Reduced-motion/transparency policy helpers; glass and springs read these, not the system directly. */
@Composable
fun effectiveGlass(glass: Color): Color =
    if (LocalReduceTransparency.current) glass.copy(alpha = 1f) else glass

@Composable
fun effectiveDuration(millis: Int): Int = if (LocalReduceMotion.current) 0 else millis

/** Locked radius scale: shell 14, cards 12, controls 8, small 4. */
val EZFinanceShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

@Composable
fun EZFinanceTheme(
    preferences: ThemePreferences,
    content: @Composable () -> Unit,
) {
    val dark = resolveDark(preferences.mode, isSystemInDarkTheme())
    val tokens = PaletteTokens.get(preferences.palette, dark, dark && preferences.amoled)
    CompositionLocalProvider(
        LocalAppColors provides appColors(tokens),
        LocalIsDarkTheme provides dark,
        LocalReduceMotion provides preferences.reduceMotion,
        LocalReduceTransparency provides preferences.reduceTransparency,
        LocalHapticsEnabled provides preferences.hapticsEnabled,
        LocalSoundsEnabled provides preferences.soundsEnabled,
        LocalSoundSuccessEnabled provides preferences.soundSuccessEnabled,
        LocalSoundErrorEnabled provides preferences.soundErrorEnabled,
        LocalGlassPrefs provides preferences.toGlassPrefs(),
    ) {
        MaterialTheme(
            colorScheme = scheme(tokens, dark),
            typography = EZFinanceTypography,
            shapes = EZFinanceShapes,
        ) {
            // Material 3 1.5 does not publish a theme-wide content color; without
            // this, any Text without an explicit color inherits near-black on a
            // dark surface (the brand bar was the visible symptom).
            CompositionLocalProvider(LocalContentColor provides tokens.text) {
                content()
            }
        }
    }
}
