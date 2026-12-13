package com.ezfinance.app.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import com.ezfinance.app.ui.common.FormatPreferences
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_theme")

/** SYSTEM follows the OS and updates live, as locked in DESIGN.md §2. */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

data class ThemePreferences(
    val palette: Palette = Palette.FOREST,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val amoled: Boolean = false,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    /** Munim kill switch (Phase 1 skeleton; BYOK engine is Phase 5). Off by default. */
    val munimEnabled: Boolean = false,
    /** Glass paint prefs (defaults = the shipped recipe, so nothing changes until touched). */
    val glassRefraction: Boolean = true,
    val glassBlurPct: Int = 100,
    val glassRimDp: Float = 2f,
    val glassTintPct: Int = 100,
    /** Dock material (UI_POLISH step 29): user-selectable, complete opaque default. */
    val dockMaterial: String = DockMaterial.OPAQUE.name,
    /** Munim edge lines (UI_POLISH): thickness 2–10dp, height 40–200dp (defaults 4/60). */
    val munimEdgeThicknessDp: Float = 4f,
    val munimEdgeHeightDp: Float = 60f,
    val munimEdgeLeftEnabled: Boolean = true,
    val munimEdgeRightEnabled: Boolean = true,
    /** Sound & haptics (Settings redesign): device-local feedback prefs. */
    val hapticsEnabled: Boolean = true,
    val soundsEnabled: Boolean = true,
    val soundSuccessEnabled: Boolean = true,
    val soundErrorEnabled: Boolean = true,
    /** Updater (Phase 8): opt-in automatic update checks, at most daily on launch. */
    val autoUpdateEnabled: Boolean = false,
    val lastUpdateCheckEpochMs: Long = 0L,
    /** Formatting prefs: local cache of the DB settings row (web parity, step 35). */
    val defaultCurrency: String = "USD",
    val numberLocale: String = "en-US",
    val dateFormat: String = "locale",
    val weekStart: Int = 1,
    val timezone: String = "UTC",
)

enum class DockMaterial(val label: String) {
    OPAQUE("Complete opaque"),
    LIQUID_OPAQUE("Liquid opaque"),
    REFRACTIVE("Transparent refracted"),
    TRANSLUCENT("Translucent"),
}

fun parseDockMaterial(value: String?): DockMaterial =
    runCatching { value?.let(DockMaterial::valueOf) }.getOrNull() ?: DockMaterial.OPAQUE

/** Munim edge ranges (UI_POLISH step 29): thickness 2–10dp, height 40–200dp. */
fun clampMunimThicknessDp(dp: Float): Float = dp.coerceIn(2f, 10f)
fun clampMunimHeightDp(dp: Float): Float = dp.coerceIn(40f, 200f)

/** Pure resolution helpers: no Android types, so they are JVM-unit-testable. */
fun resolveDark(mode: ThemeMode, systemInDarkTheme: Boolean): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> systemInDarkTheme
}

/** AMOLED is a dark-only modifier, never a seventh mode (DESIGN.md §2). */
fun resolveTokens(
    palette: Palette,
    mode: ThemeMode,
    systemInDarkTheme: Boolean,
    amoled: Boolean,
): EZColors {
    val dark = resolveDark(mode, systemInDarkTheme)
    return PaletteTokens.get(palette, dark, dark && amoled)
}

fun parsePalette(value: String?): Palette = runCatching { value?.let(Palette::valueOf) }.getOrNull() ?: Palette.FOREST

fun parseMode(value: String?): ThemeMode = runCatching { value?.let(ThemeMode::valueOf) }.getOrNull() ?: ThemeMode.SYSTEM

private object Keys {
    val PALETTE = stringPreferencesKey("palette")
    val MODE = stringPreferencesKey("mode")
    val AMOLED = booleanPreferencesKey("amoled")
    val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
    val MUNIM_ENABLED = booleanPreferencesKey("munim_enabled")
    val GLASS_REFRACTION = booleanPreferencesKey("glass_refraction")
    val GLASS_BLUR_PCT = intPreferencesKey("glass_blur_pct")
    val GLASS_RIM_DP = floatPreferencesKey("glass_rim_dp")
    val GLASS_TINT_PCT = intPreferencesKey("glass_tint_pct")
    val DOCK_MATERIAL = stringPreferencesKey("dock_material")
    val MUNIM_EDGE_THICKNESS = floatPreferencesKey("munim_edge_thickness_dp")
    val MUNIM_EDGE_HEIGHT = floatPreferencesKey("munim_edge_height_dp")
    val MUNIM_EDGE_LEFT = booleanPreferencesKey("munim_edge_left")
    val MUNIM_EDGE_RIGHT = booleanPreferencesKey("munim_edge_right")
    val HAPTICS = booleanPreferencesKey("haptics_enabled")
    val SOUNDS = booleanPreferencesKey("sounds_enabled")
    val SOUND_SUCCESS = booleanPreferencesKey("sound_success")
    val SOUND_ERROR = booleanPreferencesKey("sound_error")
    val AUTO_UPDATE = booleanPreferencesKey("auto_update_enabled")
    val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_epoch_ms")
    val FMT_CURRENCY = stringPreferencesKey("fmt_currency")
    val FMT_NUMBER_LOCALE = stringPreferencesKey("fmt_number_locale")
    val FMT_DATE_FORMAT = stringPreferencesKey("fmt_date_format")
    val FMT_WEEK_START = intPreferencesKey("fmt_week_start")
    val FMT_TIMEZONE = stringPreferencesKey("fmt_timezone")
}

/** Single owner of persisted theme state; no second state container. */
class ThemeStore(private val context: Context) {

    val preferences: Flow<ThemePreferences> = context.themeDataStore.data.map { prefs ->
        ThemePreferences(
            palette = parsePalette(prefs[Keys.PALETTE]),
            mode = parseMode(prefs[Keys.MODE]),
            amoled = prefs[Keys.AMOLED] ?: false,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
            munimEnabled = prefs[Keys.MUNIM_ENABLED] ?: false,
            glassRefraction = prefs[Keys.GLASS_REFRACTION] ?: true,
            glassBlurPct = (prefs[Keys.GLASS_BLUR_PCT] ?: 100).coerceIn(0, 100),
            glassRimDp = (prefs[Keys.GLASS_RIM_DP] ?: 2f).coerceIn(0.5f, 3f),
            glassTintPct = (prefs[Keys.GLASS_TINT_PCT] ?: 100).coerceIn(0, 100),
            dockMaterial = prefs[Keys.DOCK_MATERIAL] ?: DockMaterial.OPAQUE.name,
            munimEdgeThicknessDp = clampMunimThicknessDp(prefs[Keys.MUNIM_EDGE_THICKNESS] ?: 4f),
            munimEdgeHeightDp = clampMunimHeightDp(prefs[Keys.MUNIM_EDGE_HEIGHT] ?: 60f),
            munimEdgeLeftEnabled = prefs[Keys.MUNIM_EDGE_LEFT] ?: true,
            munimEdgeRightEnabled = prefs[Keys.MUNIM_EDGE_RIGHT] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            soundsEnabled = prefs[Keys.SOUNDS] ?: true,
            soundSuccessEnabled = prefs[Keys.SOUND_SUCCESS] ?: true,
            soundErrorEnabled = prefs[Keys.SOUND_ERROR] ?: true,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE] ?: false,
            lastUpdateCheckEpochMs = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            defaultCurrency = prefs[Keys.FMT_CURRENCY] ?: "USD",
            numberLocale = prefs[Keys.FMT_NUMBER_LOCALE] ?: "en-US",
            dateFormat = prefs[Keys.FMT_DATE_FORMAT] ?: "locale",
            weekStart = prefs[Keys.FMT_WEEK_START] ?: 1,
            timezone = prefs[Keys.FMT_TIMEZONE] ?: "UTC",
        )
    }

    suspend fun setPalette(palette: Palette) = edit { it[Keys.PALETTE] = palette.name }

    suspend fun setMode(mode: ThemeMode) = edit { it[Keys.MODE] = mode.name }

    suspend fun setAmoled(enabled: Boolean) = edit { it[Keys.AMOLED] = enabled }

    suspend fun setReduceMotion(enabled: Boolean) = edit { it[Keys.REDUCE_MOTION] = enabled }

    suspend fun setReduceTransparency(enabled: Boolean) = edit {
        it[Keys.REDUCE_TRANSPARENCY] = enabled
    }

    suspend fun setMunimEnabled(enabled: Boolean) = edit {
        it[Keys.MUNIM_ENABLED] = enabled
    }

    suspend fun setGlassRefraction(enabled: Boolean) = edit { it[Keys.GLASS_REFRACTION] = enabled }

    suspend fun setGlassBlurPct(pct: Int) = edit { it[Keys.GLASS_BLUR_PCT] = pct.coerceIn(0, 100) }

    suspend fun setGlassRimDp(dp: Float) = edit { it[Keys.GLASS_RIM_DP] = dp.coerceIn(0.5f, 3f) }

    suspend fun setGlassTintPct(pct: Int) = edit { it[Keys.GLASS_TINT_PCT] = pct.coerceIn(0, 100) }

    suspend fun setDockMaterial(material: DockMaterial) = edit { it[Keys.DOCK_MATERIAL] = material.name }

    suspend fun setMunimEdgeThicknessDp(dp: Float) = edit { it[Keys.MUNIM_EDGE_THICKNESS] = clampMunimThicknessDp(dp) }

    suspend fun setMunimEdgeHeightDp(dp: Float) = edit { it[Keys.MUNIM_EDGE_HEIGHT] = clampMunimHeightDp(dp) }

    suspend fun setMunimEdgeLeftEnabled(enabled: Boolean) = edit { it[Keys.MUNIM_EDGE_LEFT] = enabled }

    suspend fun setMunimEdgeRightEnabled(enabled: Boolean) = edit { it[Keys.MUNIM_EDGE_RIGHT] = enabled }

    suspend fun setHapticsEnabled(enabled: Boolean) = edit { it[Keys.HAPTICS] = enabled }

    suspend fun setSoundsEnabled(enabled: Boolean) = edit { it[Keys.SOUNDS] = enabled }

    suspend fun setSoundSuccessEnabled(enabled: Boolean) = edit { it[Keys.SOUND_SUCCESS] = enabled }

    suspend fun setSoundErrorEnabled(enabled: Boolean) = edit { it[Keys.SOUND_ERROR] = enabled }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) = edit { it[Keys.AUTO_UPDATE] = enabled }

    suspend fun setLastUpdateCheckEpochMs(epochMs: Long) = edit { it[Keys.LAST_UPDATE_CHECK] = epochMs }

    suspend fun setFormatPreferences(prefs: FormatPreferences) = edit {
        it[Keys.FMT_CURRENCY] = prefs.defaultCurrency
        it[Keys.FMT_NUMBER_LOCALE] = prefs.numberLocale
        it[Keys.FMT_DATE_FORMAT] = prefs.dateFormat
        it[Keys.FMT_WEEK_START] = prefs.weekStart
        it[Keys.FMT_TIMEZONE] = prefs.timezone
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.themeDataStore.edit(block)
    }
}
