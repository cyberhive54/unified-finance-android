package com.ezfinance.app.ui.common

import com.ezfinance.app.ui.theme.ThemePreferences
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * App-wide presentation prefs (web parity: settings.default_currency /
 * number_locale / date_format / week_start / timezone). Display only:
 * changing these never rewrites a stored record.
 */
data class FormatPreferences(
    val defaultCurrency: String = "USD",
    val numberLocale: String = "en-US",
    val dateFormat: String = "locale",
    /** DB/web convention: 1 = Monday, 0 = Sunday. */
    val weekStart: Int = 1,
    val timezone: String = "UTC",
    /**
     * Privacy Mode gate (Phase 3): when true, [formatAmount] renders bullets
     * instead of digits. Display-only and never persisted — [normalized]
     * deliberately drops it so masking cannot leak into stored settings.
     */
    val masked: Boolean = false,
)

/** Picker choices (web hides en-GB: its number grouping duplicates en-US). */
val NUMBER_LOCALE_CHOICES = listOf("en-IN", "en-US", "de-DE", "fr-FR")

/** Every value the DB check constraint accepts. */
val NUMBER_LOCALES = listOf("en-US", "en-IN", "de-DE", "fr-FR", "en-GB")
val DATE_FORMATS = listOf("locale", "dmy", "mdy", "ymd")

fun normalizeCurrency(value: String?): String {
    val code = value?.trim()?.uppercase().orEmpty()
    return if (code.length == 3 && code.all { it.isLetter() }) code else "USD"
}

fun normalizeNumberLocale(value: String?): String =
    if (value != null && value in NUMBER_LOCALES) value else "en-US"

fun normalizeDateFormat(value: String?): String =
    if (value != null && value in DATE_FORMATS) value else "locale"

fun normalizeWeekStart(value: Int?): Int = if (value == 0 || value == 1) value else 1

fun normalizeTimezone(value: String?): String =
    value?.trim()?.takeIf { it.isNotBlank() } ?: "UTC"

fun FormatPreferences.normalized(): FormatPreferences = FormatPreferences(
    defaultCurrency = normalizeCurrency(defaultCurrency),
    numberLocale = normalizeNumberLocale(numberLocale),
    dateFormat = normalizeDateFormat(dateFormat),
    weekStart = normalizeWeekStart(weekStart),
    timezone = normalizeTimezone(timezone),
)

/** Format prefs carried by the theme store (local cache of the DB settings row). */
fun formatPreferencesOf(theme: ThemePreferences): FormatPreferences = FormatPreferences(
    defaultCurrency = theme.defaultCurrency,
    numberLocale = theme.numberLocale,
    dateFormat = theme.dateFormat,
    weekStart = theme.weekStart,
    timezone = theme.timezone,
).normalized()

fun weekStartDay(prefs: FormatPreferences): DayOfWeek =
    if (prefs.weekStart == 0) DayOfWeek.SUNDAY else DayOfWeek.MONDAY

/**
 * Grouped amount in the user's number locale: en-IN gives Indian grouping
 * (1,23,456.78), de-DE gives 123.456,78. Always two fraction digits (money).
 * Grouping is applied manually: some platform formatters do not honour the
 * Indian 3-then-2 pattern, and money must render identically everywhere.
 */
fun formatAmount(amount: Double, prefs: FormatPreferences): String {
    if (prefs.masked) return "••••••"
    val locale = Locale.forLanguageTag(prefs.numberLocale)
    val symbols = java.text.DecimalFormatSymbols(locale)
    val formatter = NumberFormat.getNumberInstance(locale)
    formatter.minimumFractionDigits = 2
    formatter.maximumFractionDigits = 2
    formatter.isGroupingUsed = false
    val value = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
    val plain = formatter.format(value)
    val decimalSep = symbols.decimalSeparator
    val negative = plain.startsWith("-")
    val unsigned = if (negative) plain.substring(1) else plain
    val parts = unsigned.split(decimalSep)
    val intPart = parts[0]
    val fracPart = parts.getOrNull(1).orEmpty()
    val indian = prefs.numberLocale.equals("en-IN", ignoreCase = true)
    val grouped = groupInteger(intPart, symbols.groupingSeparator, indian)
    return buildString {
        if (negative) append("-")
        append(grouped)
        if (fracPart.isNotEmpty()) append(decimalSep).append(fracPart)
    }
}

private fun groupInteger(digits: String, separator: Char, indianGrouping: Boolean): String {
    if (digits.length <= 3) return digits
    val groups = mutableListOf<String>()
    var rest = digits
    groups.add(rest.takeLast(3))
    rest = rest.dropLast(3)
    val nextSize = if (indianGrouping) 2 else 3
    while (rest.length > nextSize) {
        groups.add(rest.takeLast(nextSize))
        rest = rest.dropLast(nextSize)
    }
    if (rest.isNotEmpty()) groups.add(rest)
    return groups.asReversed().joinToString(separator.toString())
}

/** ISO date (yyyy-MM-dd, optionally with a time suffix) in the user's date format. */
fun formatDateIso(iso: String?, prefs: FormatPreferences): String {
    val raw = iso?.trim().orEmpty()
    if (raw.isBlank()) return "—"
    val date = runCatching { LocalDate.parse(raw.take(10)) }.getOrNull() ?: return raw
    val locale = Locale.forLanguageTag(prefs.numberLocale)
    val formatter = when (prefs.dateFormat) {
        "dmy" -> DateTimeFormatter.ofPattern("dd/MM/yyyy", locale)
        "mdy" -> DateTimeFormatter.ofPattern("MM/dd/yyyy", locale)
        "ymd" -> DateTimeFormatter.ofPattern("yyyy-MM-dd", locale)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.format(formatter)
}
