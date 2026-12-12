package com.ezfinance.app.data.capture

import java.util.Locale

/** Numeric local confidence (plan C1): the string tier is derived from this. */
fun tierForPct(pct: Int): String = when {
    pct >= 90 -> "high"
    pct >= 75 -> "medium"
    else -> "low"
}

/** SMS/scan tier → percent (high 90 / medium 70 / low 50); numeric strings pass through (enhanced items). */
fun confidencePctForTier(tier: String): Int {
    tier.toIntOrNull()?.let { return it.coerceIn(0, 100) }
    return when (tier) {
        "high" -> 90
        "medium" -> 70
        else -> 50
    }
}

/**
 * Voice/Type parser confidence from field completeness (plan §3.1):
 * amount+direction base 50, merchant/note +20, category resolved +15,
 * target resolved (contact or group) +15, ambiguous split target −15.
 * Clamped 5–99; a missing amount gates everything (10).
 */
fun voiceConfidencePct(parse: VoiceParse): Int {
    if (parse.amount == null) return 10
    var score = 50
    if (!parse.merchant.isNullOrBlank() || !parse.note.isNullOrBlank()) score += 20
    if (!parse.categoryHint.isNullOrBlank()) score += 15
    if (!parse.contactName.isNullOrBlank() || parse.groupId != null) score += 15
    if (parse.needsGroupPick) score -= 15
    return score.coerceIn(5, 99)
}

/**
 * Scan confidence: amount base 50, then +15 each for direction known,
 * merchant and date; very low OCR yield caps the score at 60.
 */
fun scanConfidencePct(
    amountPresent: Boolean,
    directionKnown: Boolean,
    merchantPresent: Boolean,
    datePresent: Boolean,
    ocrTextLength: Int,
): Int {
    if (!amountPresent) return 5
    var score = 50
    if (directionKnown) score += 15
    if (merchantPresent) score += 15
    if (datePresent) score += 15
    if (ocrTextLength < 40) score = minOf(score, 60)
    return score.coerceIn(5, 99)
}

/** Wording ladder (plan §3.2): confidence steers by LABEL only — never by size/bold/width. */
data class CaptureActionLabels(
    val primary: String,
    val secondary: String,
    val escalationIsPrimary: Boolean,
)

fun captureActionLabels(confidencePct: Int, noun: String, escalationBase: String): CaptureActionLabels = when {
    confidencePct >= 95 -> CaptureActionLabels(
        primary = "Add $noun",
        secondary = "$escalationBase instead",
        escalationIsPrimary = false,
    )
    confidencePct >= 90 -> CaptureActionLabels(
        primary = "Add $noun",
        secondary = "$escalationBase to check",
        escalationIsPrimary = false,
    )
    confidencePct >= 75 -> CaptureActionLabels(
        primary = "$escalationBase to check",
        secondary = "Add anyway",
        escalationIsPrimary = true,
    )
    else -> CaptureActionLabels(
        primary = "$escalationBase to fix this",
        secondary = "Enter manually",
        escalationIsPrimary = true,
    )
}

/**
 * Utterances the local parser cannot complete (delete/search/summary/…):
 * the capture preview escalates these to Munim instead of guessing.
 */
fun isComplexCaptureIntent(text: String): Boolean {
    val lower = text.lowercase(Locale.US)
    if (lower.isBlank()) return false
    val phrases = listOf(
        "how much", "delete", "remove", "undo", "search", "find my", "list my",
        "show me", "show my", "summary", "summarize", "report", "balance",
        "analytics", "chart", "graph", "budget", "total spent", "spent on",
        "refund status", "edit transaction", "change the",
    )
    return phrases.any { it in lower }
}
