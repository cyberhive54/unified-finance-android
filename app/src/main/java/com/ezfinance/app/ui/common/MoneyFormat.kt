package com.ezfinance.app.ui.common

import java.util.Locale

/**
 * One money formatter for every screen; grouping/decimal follow the user's
 * number locale (FormatPreferences), defaulting to en-US (previous behaviour).
 */
fun money(currency: String, amount: Double, prefs: FormatPreferences = FormatPreferences()): String =
    "$currency ${formatAmount(amount, prefs)}"

/** Symbol-first money (₹ for INR) for the Home big cards; falls back to the
 *  code prefix when the locale has no distinct symbol. Hidden renders dots. */
fun symbolMoney(values: Map<String, Double>, prefs: FormatPreferences, hidden: Boolean = false): String {
    if (values.isEmpty()) return "—"
    if (hidden) return "••••••"
    return values.entries.sortedBy { it.key }.joinToString(" · ") { (currency, amount) ->
        val symbol = runCatching {
            java.util.Currency.getInstance(currency).getSymbol(Locale.forLanguageTag(prefs.numberLocale))
        }.getOrNull()
        if (symbol != null && symbol != currency) "$symbol${formatAmount(amount, prefs)}"
        else money(currency, amount, prefs)
    }
}

fun symbolMoneySingle(currency: String, amount: Double, prefs: FormatPreferences, hidden: Boolean = false): String =
    symbolMoney(mapOf(currency to amount), prefs, hidden)

fun money(values: Map<String, Double>, prefs: FormatPreferences = FormatPreferences()): String =
    if (values.isEmpty()) {
        "—"
    } else {
        values.entries.sortedBy { it.key }.joinToString(" · ") { (currency, amount) ->
            money(currency, amount, prefs)
        }
    }
