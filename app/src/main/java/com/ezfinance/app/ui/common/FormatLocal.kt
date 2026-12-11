package com.ezfinance.app.ui.common

import androidx.compose.runtime.compositionLocalOf

/** App-wide format prefs, provided at the root from the synced settings (web FormatProvider parity). */
val LocalFormatPreferences = compositionLocalOf { FormatPreferences() }
