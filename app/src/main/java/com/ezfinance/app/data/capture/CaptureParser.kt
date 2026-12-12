package com.ezfinance.app.data.capture

import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * On-device SMS/notification payment parser (plan §3.2). Pure Kotlin: no Android
 * imports, so every rule is JVM-unit-testable with synthetic fixtures. Raw bodies
 * are parsed here and never leave the device except as parsed fields (the raw
 * body is purged from storage once an item is Added/Dismissed).
 */
data class ParsedCapture(
    val amount: Double,
    /** "debit" (money out) or "credit" (money in). */
    val direction: String,
    val merchant: String? = null,
    val accountLast4: String? = null,
    val currency: String = "INR",
    val ref: String? = null,
    val balanceAfter: Double? = null,
    val categoryHint: String? = null,
    val confidence: String = "low",
) {
    /** Numeric percent derived from the stored tier (or a numeric string after Munim enhancement). */
    val confidencePct: Int get() = confidencePctForTier(confidence)
}

data class CaptureRule(
    val merchantKeyword: String,
    val category: String? = null,
    val accountId: String? = null,
)

interface CaptureParser {
    /** Returns a full (amount + direction) match, or null to try the next parser. */
    fun tryParse(sender: String, body: String): ParsedCapture?
}

private fun parseAmount(raw: String): Double? =
    raw.replace(",", "").toDoubleOrNull()

/**
 * Audit L6: amount symbols beyond INR. Order matters — explicit codes and ₹
 * win before bare symbols; ¥ maps to JPY (CNY shares the glyph, SMS context
 * decides the rest downstream via account currency at confirm time).
 */
private val AMOUNT_SYMBOLS: List<Pair<Regex, String>> = listOf(
    Regex("""(?:Rs\.?|INR|₹)""", RegexOption.IGNORE_CASE) to "INR",
    Regex("""USD|\$""", RegexOption.IGNORE_CASE) to "USD",
    Regex("""EUR|€""") to "EUR",
    Regex("""GBP|£""") to "GBP",
    Regex("""JPY|¥""") to "JPY",
)

private fun amountRegexFor(symbol: Regex): Regex =
    Regex("""(?:${symbol.pattern})\s*([\d][\d,]*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

internal fun amountMatch(body: String): Double? {
    for ((symbol, _) in AMOUNT_SYMBOLS) {
        amountRegexFor(symbol).find(body)?.let { return parseAmount(it.groupValues[1]) }
    }
    return null
}

internal fun currencyOfAmount(body: String): String {
    for ((symbol, currency) in AMOUNT_SYMBOLS) {
        val match = amountRegexFor(symbol).find(body) ?: continue
        // An INR/Rs mention anywhere wins over a stray $ in the same message.
        if (currency != "INR" && Regex("""(?:Rs\.?|INR|₹)""", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
            return "INR"
        }
        return currency
    }
    return "INR"
}

internal fun amountMatches(body: String): List<Double> =
    AMOUNT_SYMBOLS.flatMap { (symbol, _) -> amountRegexFor(symbol).findAll(body).map { parseAmount(it.groupValues[1]) } }
        .filterNotNull()

internal fun directionOf(body: String): String? {
    val lower = body.lowercase()
    val debitWords = listOf("debited", "debit", "paid", "sent", "withdrawn", "spent", "purchase")
    val creditWords = listOf("credited", "credit", "received", "deposited", "refund")
    val debitHit = debitWords.any { it in lower }
    val creditHit = creditWords.any { it in lower }
    return when {
        debitHit && !creditHit -> "debit"
        creditHit && !debitHit -> "credit"
        else -> null
    }
}

internal fun accountLast4(body: String): String? {
    val patterns = listOf(
        Regex("""(?:ending|endswith|xx|XX|\*\*\*?|a/c|account|card)[^\d]{0,12}(\d{4})\b"""),
        Regex("""(\d{4})\s*(?:debited|credited)"""),
    )
    return patterns.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1) }
}

internal fun upiRef(body: String): String? =
    Regex("""(?:Ref(?:erence)?\s*(?:No\.?)?|RRN|UTR)\s*[:#]?\s*([A-Za-z0-9]{8,22})""", RegexOption.IGNORE_CASE)
        .find(body)?.groupValues?.get(1)

internal fun balanceAfter(body: String): Double? {
    val match = Regex(
        """(?:Avl\s*(?:Bal|Balance)|Balance)[:\s]*(?:Rs\.?|INR|₹|\$|€|£|¥)?\s*([\d][\d,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE,
    ).find(body) ?: return null
    return parseAmount(match.groupValues[1])
}

private val categoryKeywords: List<Pair<String, String>> = listOf(
    "sabzi" to "Groceries", "kirana" to "Groceries", "groceries" to "Groceries",
    "swiggy" to "Food", "zomato" to "Food", "restaurant" to "Food", "cafe" to "Food",
    "uber" to "Travel", "ola" to "Travel", "irctc" to "Travel", "metro" to "Travel",
    "hpcl" to "Fuel", "indian oil" to "Fuel", "petrol" to "Fuel", "fuel" to "Fuel",
    "electricity" to "Utilities", "bescom" to "Utilities", "water bill" to "Utilities",
    "broadband" to "Utilities", "jio" to "Utilities", "airtel" to "Utilities",
    "amazon" to "Shopping", "flipkart" to "Shopping", "myntra" to "Shopping",
    "salary" to "Income", "interest credited" to "Income", "refund" to "Income",
    "rent" to "Housing", "emi" to "Loan", "loan" to "Loan",
)

fun categoryHintFor(text: String): String? {
    val lower = text.lowercase()
    return categoryKeywords.firstOrNull { it.first in lower }?.second
}

fun confidenceFor(parsed: ParsedCapture): String = when {
    parsed.merchant != null || parsed.accountLast4 != null -> "high"
    else -> "medium"
}

/** Statement-due and promo messages must never become payments (LQD pattern). */
fun isSpamOrStatement(body: String): Boolean {
    val lower = body.lowercase()
    val otp = "otp" in lower || "one time password" in lower || "verification code" in lower || "do not share" in lower
    if (otp) return true
    val isStatement = "statement" in lower && ("due" in lower || "total amount" in lower)
    val hasPaymentVerb = listOf("debited", "credited", "paid", "received", "sent").any { it in lower }
    if (isStatement && !hasPaymentVerb) return true
    val promoWords = listOf("pre-approved", "pre approved", "win cash", "click here", "offer expires", "loan approved", "cashback offer")
    if (promoWords.any { it in lower } && !hasPaymentVerb) return true
    return false
}

internal fun merchantFrom(body: String): String? {
    val patterns = listOf(
        Regex("""(?:to|at|from)\s+(?:UPI/)?([A-Za-z][A-Za-z0-9 .&'-]{1,40}?)(?:\s+on\s|\s+via\s|\s+for\s|\.|,)"""),
        Regex("""UPI[/:\s]*([A-Za-z0-9.\-_@]{3,40})"""),
        Regex("""(?:paid|sent|received)\s+(?:to|from)\s+([A-Za-z][A-Za-z0-9 .&'-]{1,40}?)(?:\s+on\s|\s+via\s|\.|,)"""),
    )
    val raw = patterns.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1) } ?: return null
    val cleaned = raw.trim().trim('.', ',')
    return cleaned.takeIf { it.length >= 2 && !it.startsWith("UPI", ignoreCase = true) }
}

/** Indian bank/UPI templates (synthetic public-format templates, no personal data). */
class IndiaParser : CaptureParser {
    override fun tryParse(sender: String, body: String): ParsedCapture? {
        if (isSpamOrStatement(body)) return null
        val amount = amountMatch(body) ?: return null
        val direction = directionOf(body) ?: return null
        val merchant = merchantFrom(body)
        val parsed = ParsedCapture(
            amount = amount,
            direction = direction,
            currency = currencyOfAmount(body),
            merchant = merchant,
            accountLast4 = accountLast4(body),
            ref = upiRef(body),
            balanceAfter = balanceAfter(body),
            categoryHint = categoryHintFor(body),
        )
        return parsed.copy(confidence = confidenceFor(parsed))
    }
}

/** Generic fallback: amount + direction words anywhere in the text. */
class GenericParser : CaptureParser {
    override fun tryParse(sender: String, body: String): ParsedCapture? {
        if (isSpamOrStatement(body)) return null
        val amount = amountMatch(body) ?: return null
        val direction = directionOf(body) ?: return null
        val parsed = ParsedCapture(
            amount = amount,
            direction = direction,
            currency = currencyOfAmount(body),
            merchant = merchantFrom(body),
            accountLast4 = accountLast4(body),
            categoryHint = categoryHintFor(body),
            confidence = "low",
        )
        return parsed.copy(confidence = confidenceFor(parsed))
    }
}

/** Amount-only messages still surface (Low confidence) for manual completion. */
fun parseAnyAmount(sender: String, body: String): ParsedCapture? {
    if (isSpamOrStatement(body)) return null
    val amount = amountMatch(body) ?: return null
    return ParsedCapture(
        amount = amount,
        direction = "",
        currency = currencyOfAmount(body),
        merchant = merchantFrom(body),
        accountLast4 = accountLast4(body),
        confidence = "low",
    )
}

object ParserRegistry {
    val parsers: List<CaptureParser> = listOf(IndiaParser(), GenericParser())

    /** First full match wins; amount-only falls through to Low. Spam returns null. */
    fun parse(sender: String, body: String): ParsedCapture? {
        if (isSpamOrStatement(body)) return null
        return parsers.firstNotNullOfOrNull { it.tryParse(sender, body) } ?: parseAnyAmount(sender, body)
    }
}

/** Dedup layer 1: SHA-256(sender + body + 5-minute bucket). Same SMS never twice. */
fun dedupHash(sender: String, body: String, timestampEpochMs: Long): String {
    val bucket = timestampEpochMs / 300_000L
    val input = "$sender|$body|$bucket"
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** Dedup layer 2: same payment seen via two sources merges (amount + ±5min + merchant similarity). */
fun reconciles(a: ParsedCapture, aTimeMs: Long, b: ParsedCapture, bTimeMs: Long): Boolean {
    if (a.amount != b.amount || a.direction != b.direction) return false
    if (kotlin.math.abs(aTimeMs - bTimeMs) > 300_000L) return false
    val am = a.merchant?.lowercase()
    val bm = b.merchant?.lowercase()
    if (am == null || bm == null) return true
    return am.contains(bm) || bm.contains(am) || am.take(6) == bm.take(6)
}

/** Learned user rules override parser guesses (category/account). */
fun applyRules(parsed: ParsedCapture, rules: List<CaptureRule>): ParsedCapture {
    val merchant = parsed.merchant?.lowercase() ?: return parsed
    val rule = rules.firstOrNull { merchant.contains(it.merchantKeyword.lowercase()) } ?: return parsed
    return parsed.copy(categoryHint = rule.category ?: parsed.categoryHint)
}

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

fun capturedDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMs).atZone(zone).format(dateFormatter)
