package com.ezfinance.app.ui.common

import java.util.Locale

/** One money formatter for every slice-2 screen; no module hard-codes a currency symbol. */
fun money(currency: String, amount: Double): String =
    String.format(Locale.US, "%s %,.2f", currency, amount)

fun money(values: Map<String, Double>): String = if (values.isEmpty()) {
    "—"
} else {
    values.entries.sortedBy { it.key }.joinToString(" · ") { (currency, amount) -> money(currency, amount) }
}
