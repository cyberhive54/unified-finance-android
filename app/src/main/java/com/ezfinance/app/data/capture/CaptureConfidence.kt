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

/** Module/kind classification for Quick Add cards (boundary locked 2026-12-13, plan §8). */
enum class CaptureKind { EXPENSE, INCOME, TRANSFER, LEDGER, GROUP_EXPENSE, SETTLEMENT, GOAL_CONTRIBUTE, UNKNOWN }

/** Reference tokens supplied by the caller from loaded records (name/last-4/group/goal matching). */
data class KindRefs(
    val accountTokens: List<String> = emptyList(),
    val contactTokens: List<String> = emptyList(),
    val groupNames: List<String> = emptyList(),
    val goalNames: List<String> = emptyList(),
)

data class CaptureDetection(
    val kind: CaptureKind,
    val accountTokensFound: List<String> = emptyList(),
    val personToken: String? = null,
    val groupName: String? = null,
    val goalName: String? = null,
)

/**
 * Classifies a parsed utterance into its module/kind. Detection order:
 * settlement → transfer → goal top-up → split → ledger (person) → income
 * (credit direction) → expense (merchant/amount) → unknown (never guessed).
 */
fun detectCaptureKind(text: String, parse: VoiceParse, refs: KindRefs): CaptureDetection {
    val lower = text.lowercase(Locale.US)
    val tokens = tokenize(text)
    val accountsFound = refs.accountTokens.filter { token -> token in tokens || lower.contains(token) }
    val personToken = refs.contactTokens.firstOrNull { it in tokens }
    val groupName = refs.groupNames.firstOrNull { lower.contains(it.lowercase(Locale.US)) }
    val goalName = refs.goalNames.firstOrNull { lower.contains(it.lowercase(Locale.US)) }
        ?: tokens.indexOf("fund").takeIf { it > 0 }?.let { idx -> "${tokens[idx - 1]} fund" }
    val kind = when {
        "settled" in tokens || "settle" in tokens -> CaptureKind.SETTLEMENT
        "transfer" in tokens || accountsFound.size >= 2 -> CaptureKind.TRANSFER
        (tokens.contains("fund") || tokens.contains("goal")) &&
            tokens.any { it in setOf("dala", "dalwaya", "add", "contribute", "jama", "bhar") } -> CaptureKind.GOAL_CONTRIBUTE
        parse.isSplit -> CaptureKind.GROUP_EXPENSE
        parse.contactName != null || personToken != null -> CaptureKind.LEDGER
        parse.direction == "in" -> CaptureKind.INCOME
        parse.merchant != null || parse.amount == null -> CaptureKind.EXPENSE
        else -> CaptureKind.UNKNOWN
    }
    return CaptureDetection(kind, accountsFound, personToken, groupName, goalName)
}

private val explicitCategoryWords = setOf("food", "groceries", "travel", "bills", "shopping", "income", "salary")

private val merchantCategoryHistory = mapOf(
    "swiggy" to "Food", "zomato" to "Food", "cafe" to "Food", "restaurant" to "Food",
    "uber" to "Travel", "ola" to "Travel", "irctc" to "Travel", "petrol" to "Fuel",
    "amazon" to "Shopping", "flipkart" to "Shopping", "myntra" to "Shopping",
    "bescom" to "Utilities", "electricity" to "Utilities",
)

/** Category for a capture: spoken category words count as chosen; merchant history is a suggestion. */
fun categorySuggestion(text: String, parse: VoiceParse): Pair<String?, Boolean> {
    val tokens = tokenize(text)
    val explicit = tokens.any { it in explicitCategoryWords }
    if (parse.categoryHint != null) return parse.categoryHint to !explicit
    val hist = parse.merchant?.lowercase(Locale.US)?.let { merchantCategoryHistory[it] }
    return if (hist != null) hist to true else null to false
}

/** Rebuilds the input-box sentence from card fields (edit in card ↔ input box sync). */
fun buildCaptureSentence(
    kind: CaptureKind,
    title: String,
    amount: String,
    dirIn: Boolean,
    deps: Map<String, String>,
): String? {
    val amt = amount.trim()
    fun firstToken(s: String?): String = s?.trim()?.lowercase(Locale.US)?.split(" ")?.firstOrNull().orEmpty()
    return when (kind) {
        CaptureKind.EXPENSE -> "${title.lowercase(Locale.US)} $amt kharch kiye".trim()
        CaptureKind.INCOME -> "${title.lowercase(Locale.US)} $amt mila".trim()
        CaptureKind.TRANSFER -> "transfer $amt ${firstToken(deps["fromAccount"])} to ${firstToken(deps["toAccount"])}"
        CaptureKind.LEDGER -> if (dirIn) {
            "${firstToken(deps["person"])} se $amt mila"
        } else {
            "${firstToken(deps["person"])} ko $amt diye"
        }
        CaptureKind.SETTLEMENT -> "${firstToken(deps["from"])} settled $amt for ${deps["group"]?.lowercase(Locale.US).orEmpty()}".trim()
        CaptureKind.GROUP_EXPENSE -> "split $amt ${title.lowercase(Locale.US)} ${deps["group"]?.lowercase(Locale.US).orEmpty()}".trim()
        CaptureKind.GOAL_CONTRIBUTE -> "${deps["goal"]?.lowercase(Locale.US).orEmpty()} me $amt dala".trim()
        CaptureKind.UNKNOWN -> null
    }
}
