package com.ezfinance.app.ui.common

/**
 * One money formatter for every screen; grouping/decimal follow the user's
 * number locale (FormatPreferences), defaulting to en-US (previous behaviour).
 */
fun money(currency: String, amount: Double, prefs: FormatPreferences = FormatPreferences()): String =
    "$currency ${formatAmount(amount, prefs)}"

fun money(values: Map<String, Double>, prefs: FormatPreferences = FormatPreferences()): String =
    if (values.isEmpty()) {
        "—"
    } else {
        values.entries.sortedBy { it.key }.joinToString(" · ") { (currency, amount) ->
            money(currency, amount, prefs)
        }
    }
