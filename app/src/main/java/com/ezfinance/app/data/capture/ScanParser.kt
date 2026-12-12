package com.ezfinance.app.data.capture

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Kind of scan document detected from OCR text. */
enum class ScanKind { UPI, RECEIPT, GENERIC }

/** Parsed scan result: suggestion fields plus the OCR-extracted transaction date. */
data class ScanResult(
    val parsed: ParsedCapture,
    val kind: ScanKind,
    val dateIso: String? = null,
) {
    /** Numeric local confidence from template fields matched (plan C1). */
    val confidencePct: Int
        get() = scanConfidencePct(
            amountPresent = parsed.amount > 0,
            directionKnown = parsed.direction.isNotBlank(),
            merchantPresent = !parsed.merchant.isNullOrBlank(),
            datePresent = dateIso != null,
            ocrTextLength = Int.MAX_VALUE,
        )
}

/** One receipt line item extracted from OCR text (Quick Add scan cards). */
data class ScanLineItem(val title: String, val amount: Double)

/**
 * Splits OCR lines into per-item cards: lines ending in an amount become
 * items; total/balance/tax lines are excluded (callers fall back to the
 * parsed total when fewer than two items survive).
 */
fun parseScanLineItems(lines: List<String>): List<ScanLineItem> {
    val excluded = listOf("total", "balance", "subtotal", "tax", "change", "amount due", "bill amount", "cash", "card")
    val out = mutableListOf<ScanLineItem>()
    for (raw in lines) {
        val line = raw.trim()
        if (line.isBlank()) continue
        val lower = line.lowercase(Locale.US)
        if (excluded.any { it in lower }) continue
        val match = Regex("""^(.*?)[\s:\-]*₹?\s*([\d][\d,]*(?:\.\d{1,2})?)\s*$""").find(line) ?: continue
        val title = match.groupValues[1].trim().trimEnd('-', ':', '.').trim()
        val amount = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: continue
        if (title.length < 3 || amount <= 0) continue
        out += ScanLineItem(title = title.take(40), amount = amount)
        if (out.size >= 10) break
    }
    return out
}

private val upiMarkers = listOf("upi", "gpay", "google pay", "phonepe", "phone pe", "paytm", "bhim", "paid to", "payment successful", "txn id", "utr")

private val datePatterns = listOf(
    "dd/MM/yyyy", "dd-MM-yyyy", "dd/MM/yy", "dd-MM-yy",
    "dd MMM yyyy", "dd MMMM yyyy", "dd MMM yy",
    "yyyy-MM-dd", "MM/dd/yyyy",
)

internal fun findScanDate(lines: List<String>, referenceDate: LocalDate? = null): String? {
    val joined = lines.joinToString("\n")
    val candidates = listOf(
        Regex("""\d{1,2}[/-]\d{1,2}[/-]\d{2,4}"""),
        Regex("""\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{2,4}""", RegexOption.IGNORE_CASE),
        Regex("""\d{4}-\d{2}-\d{2}"""),
    )
    for (pattern in candidates) {
        for (match in pattern.findAll(joined)) {
            val raw = match.value
            // Audit M4: ambiguous numerics (04/05/2026) may parse both ways — when
            // a capture reference date exists, keep the parse nearest to it.
            val parses = datePatterns.mapNotNull { formatterPattern ->
                runCatching {
                    LocalDate.parse(raw, DateTimeFormatter.ofPattern(formatterPattern, Locale.ENGLISH))
                }.getOrNull()
            }.distinct()
            if (parses.isEmpty()) continue
            val chosen = if (referenceDate != null && parses.size > 1) {
                parses.minByOrNull { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(referenceDate, it)) }!!
            } else {
                parses.first()
            }
            return chosen.toString()
        }
    }
    return null
}

private fun scanRef(fullText: String): String? =
    upiRef(fullText)
        ?: Regex("""(?:UTR|Txn(?:action)?\s*ID|Transaction\s*ID|Ref(?:erence)?\s*(?:No\.?|ID|Number)?)[:#]?\s*([A-Za-z0-9]{6,22})""", RegexOption.IGNORE_CASE)
            .find(fullText)?.groupValues?.get(1)

private fun confidenceForFields(
    amountPresent: Boolean,
    directionKnown: Boolean,
    merchantPresent: Boolean,
    datePresent: Boolean,
    ocrTextLength: Int,
): String = tierForPct(
    scanConfidencePct(amountPresent, directionKnown, merchantPresent, datePresent, ocrTextLength),
)

private fun largestAmount(fullText: String): Double? = amountMatches(fullText).maxOrNull()

/**
 * Audit M5: UPI success screens also show the remaining balance, often larger
 * than the payment. Prefer amounts on/near payment lines and exclude
 * balance-context amounts before falling back to the largest number.
 */
private fun upiAmount(lines: List<String>, fullText: String): Double? {
    fun isBalanceLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        return "balance" in lower || "avl bal" in lower || "available bal" in lower
    }
    val nonBalance = lines.filterNot { isBalanceLine(it) }
    for (line in nonBalance) {
        val lower = line.lowercase(Locale.US)
        if ("paid" in lower || lower.startsWith("amount") || "amount paid" in lower) {
            amountMatches(line).firstOrNull()?.let { return it }
        }
    }
    val nonBalanceText = nonBalance.joinToString("\n")
    return amountMatches(nonBalanceText).maxOrNull() ?: largestAmount(fullText)
}

private fun totalLineAmount(lines: List<String>): Double? {
    val totalLines = lines.filter { line ->
        val lower = line.lowercase(Locale.US)
        ("total" in lower || "amount due" in lower) && amountMatches(line).isNotEmpty()
    }
    if (totalLines.isEmpty()) return null
    // Grand total is normally the last Total line on a receipt.
    return amountMatches(totalLines.last()).lastOrNull()
}

private fun upiMerchant(lines: List<String>, spaced: String): String? {
    for (line in lines) {
        val paidTo = Regex("""paid\s+to[:\s]*(.+)""", RegexOption.IGNORE_CASE).find(line)
        paidTo?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it.take(40) }
        val toLine = Regex("""^to[:\s]+(.+)""", RegexOption.IGNORE_CASE).find(line.trim())
        toLine?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it.take(40) }
    }
    return merchantFrom(spaced)
}

/**
 * Parse OCR text (receipt / UPI success screen / generic) into staging fields.
 * Pure JVM logic over OCR *text* — templates are synthetic public formats.
 * Amount hunt: receipts prefer the Total line (grand total); UPI screens take
 * the hero (largest) amount. Returns null for spam/OTP or no-amount images.
 */
fun parseScan(lines: List<String>, capturedAtMs: Long? = null): ScanResult? {
    val cleanLines = lines.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanLines.isEmpty()) return null
    val fullText = cleanLines.joinToString("\n")
    if (isSpamOrStatement(fullText)) return null
    val lower = fullText.lowercase(Locale.US)
    val spaced = cleanLines.joinToString(" ")
    val dateIso = findScanDate(
        cleanLines,
        capturedAtMs?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() },
    )

    val isUpi = upiMarkers.any { it in lower }
    val isReceipt = !isUpi && ("receipt" in lower || "invoice" in lower || "bill no" in lower || "total" in lower)

    val amount: Double?
    val merchant: String?
    val direction: String?
    val kind: ScanKind
    when {
        isUpi -> {
            kind = ScanKind.UPI
            amount = upiAmount(cleanLines, fullText)
            merchant = upiMerchant(cleanLines, spaced.trim())
            direction = directionOf(fullText) ?: "debit"
        }
        isReceipt -> {
            kind = ScanKind.RECEIPT
            amount = totalLineAmount(cleanLines) ?: largestAmount(fullText)
            merchant = cleanLines.firstOrNull()?.take(40)
            direction = directionOf(fullText) ?: "debit"
        }
        else -> {
            kind = ScanKind.GENERIC
            val generic = ParserRegistry.parse("scan", fullText)
            amount = largestAmount(fullText) ?: generic?.amount
            merchant = generic?.merchant
            direction = generic?.direction?.takeIf { it.isNotBlank() }
        }
    }
    if (amount == null) return null
    val resolvedDirection = direction?.takeIf { it.isNotBlank() } ?: ""
    val ref = scanRef(fullText)
    val parsed = ParsedCapture(
        amount = amount,
        direction = resolvedDirection,
        merchant = merchant,
        accountLast4 = accountLast4(fullText),
        ref = ref,
        balanceAfter = balanceAfter(fullText),
        categoryHint = categoryHintFor(fullText),
        confidence = confidenceForFields(
            amountPresent = true,
            directionKnown = resolvedDirection.isNotBlank(),
            merchantPresent = !merchant.isNullOrBlank(),
            datePresent = dateIso != null,
            ocrTextLength = fullText.length,
        ),
    )
    return ScanResult(parsed = parsed, kind = kind, dateIso = dateIso)
}
