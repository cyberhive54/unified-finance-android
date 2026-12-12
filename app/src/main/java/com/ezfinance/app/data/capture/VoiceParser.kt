package com.ezfinance.app.data.capture

import java.time.LocalDate
import java.util.Locale

/** A group the voice parser may route a split utterance to. */
data class GroupRef(
    val id: String,
    val name: String,
    val memberNames: List<String> = emptyList(),
)

/**
 * Suggestion-only voice parse (plan §1.4): never writes anything. The review
 * drawer prefills from these fields and every field stays editable.
 */
data class VoiceParse(
    val amount: Double? = null,
    val direction: String = "out",
    val merchant: String? = null,
    val contactName: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val categoryHint: String? = null,
    val date: String? = null,
    val isSplit: Boolean = false,
    val splitPeople: List<String> = emptyList(),
    val needsGroupPick: Boolean = false,
    val amountMissing: Boolean = false,
    val note: String? = null,
) {
    /** Local confidence 5–99 from field completeness (plan C1); derived, not stored. */
    val confidencePct: Int get() = voiceConfidencePct(this)
}

private val unitWords = mapOf(
    "ek" to 1.0, "one" to 1.0,
    "do" to 2.0, "two" to 2.0,
    "teen" to 3.0, "three" to 3.0,
    "chaar" to 4.0, "four" to 4.0,
    "paanch" to 5.0, "five" to 5.0,
    "chhah" to 6.0, "six" to 6.0,
    "saat" to 7.0, "seven" to 7.0,
    "aath" to 8.0, "eight" to 8.0,
    "nau" to 9.0, "nine" to 9.0,
    "das" to 10.0, "ten" to 10.0,
    "gyarah" to 11.0, "eleven" to 11.0,
    "baarah" to 12.0, "twelve" to 12.0,
    "terah" to 13.0, "thirteen" to 13.0,
    "chaudah" to 14.0, "fourteen" to 14.0,
    "pandrah" to 15.0, "fifteen" to 15.0,
    "solah" to 16.0, "sixteen" to 16.0,
    "satrah" to 17.0, "seventeen" to 17.0,
    "atharah" to 18.0, "eighteen" to 18.0,
    "unnis" to 19.0, "nineteen" to 19.0,
    "bees" to 20.0, "twenty" to 20.0,
    "ikkis" to 21.0, "twentyone" to 21.0,
    "baais" to 22.0, "twentytwo" to 22.0,
    "tees" to 30.0, "thirty" to 30.0,
    "chaalees" to 40.0, "forty" to 40.0,
    "pachaas" to 50.0, "fifty" to 50.0,
    "saath" to 60.0, "sixty" to 60.0,
    "assi" to 80.0, "eighty" to 80.0,
    "nabbe" to 90.0, "ninety" to 90.0,
)

private val scaleWords = mapOf(
    "sau" to 100.0, "hundred" to 100.0,
    "hazaar" to 1_000.0, "hajar" to 1_000.0, "thousand" to 1_000.0,
    "lakh" to 100_000.0, "crore" to 10_000_000.0,
    "million" to 1_000_000.0,
)

private val factorWords = mapOf(
    "dhai" to 2.5, "aadha" to 0.5, "dedh" to 1.5,
)

private val merchantKeywords = listOf(
    "swiggy", "zomato", "petrol", "uber", "ola", "amazon", "flipkart", "myntra",
    "irctc", "bescom", "electricity", "goldman", "cafe", "restaurant", "pizza",
)

private val creditStems = listOf("mila", "mile", "mili", "aaya", "aayi", "receiv", "credit", "salary", "refund")
private val debitStems = listOf("kharch", "diya", "diye", "gaya", "paid", "spent", "liya", "dalwaya", "bheja", "feka")
private val futureStems = listOf("karunga", "karungi", "dunga", "dungi", "hoga", "hogi", "denge", "bhejunga")

fun levenshtein(a: String, b: String): Int {
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
        }
        val swap = prev; prev = curr; curr = swap
    }
    return prev[b.length]
}

internal fun tokenize(transcript: String): List<String> =
    transcript.lowercase(Locale.US)
        .split(Regex("""[^a-z0-9.,]+"""))
        .map { it.trim('.', ',') }
        .filter { it.isNotEmpty() }

/** Evaluate a run of number words: units/tens add, scales flush, factors (dhai…) scale the next scale. */
private fun evaluateWordPhrase(words: List<String>): Double? {
    var total = 0.0
    var current = 0.0
    var pendingFactor: Double? = null
    var decimalDivisor: Double? = null
    var sawNumber = false
    for (word in words) {
        when {
            word == "point" -> decimalDivisor = 10.0
            word in factorWords -> pendingFactor = factorWords[word]
            word in scaleWords -> {
                val scale = scaleWords.getValue(word)
                val base = when {
                    current != 0.0 -> current * (pendingFactor ?: 1.0)
                    pendingFactor != null -> pendingFactor
                    else -> 1.0 // "sau" alone = 100
                }
                total += base * scale
                current = 0.0
                pendingFactor = null
                decimalDivisor = null
                sawNumber = true
            }
            word in unitWords -> {
                val value = unitWords.getValue(word)
                if (decimalDivisor != null) {
                    current += value / decimalDivisor
                    decimalDivisor *= 10.0
                } else {
                    current += value
                }
                sawNumber = true
            }
        }
    }
    if (!sawNumber) return null
    val tail = if (pendingFactor != null && current == 0.0) total else total + current * (pendingFactor ?: 1.0)
    return tail.takeIf { it > 0 }
}

private fun findAmount(tokens: List<String>): Double? {
    // Digits first (recognizers usually return digits), skipping date numbers ("5 tarikh").
    for ((index, token) in tokens.withIndex()) {
        if (token.firstOrNull()?.isDigit() != true) continue
        if (tokens.getOrNull(index + 1) == "tarikh") continue
        val value = token.replace(",", "").toDoubleOrNull() ?: continue
        var amount = value
        val next = tokens.getOrNull(index + 1)
        val prev = tokens.getOrNull(index - 1)
        if (prev != null && prev in factorWords) amount *= factorWords.getValue(prev)
        if (next != null && next in scaleWords) amount *= scaleWords.getValue(next)
        if (amount > 0) return amount
    }
    // Word numbers: longest qualifying run wins.
    var best: Double? = null
    var run = mutableListOf<String>()
    fun flush() {
        if (run.isNotEmpty()) {
            val evaluated = evaluateWordPhrase(run)
            if (evaluated != null && (best == null || run.size >= 2)) best = evaluated
            run = mutableListOf()
        }
    }
    for (token in tokens) {
        if (token in unitWords || token in scaleWords || token in factorWords || token == "point") {
            run += token
        } else {
            flush()
        }
    }
    flush()
    return best
}

private fun matchContacts(tokens: List<String>, transcriptLower: String, contacts: List<String>): List<String> {
    val tokenSet = tokens.toSet()
    return contacts.filter { contact ->
        val name = contact.lowercase(Locale.US).trim()
        if (name.isEmpty()) return@filter false
        if (name in transcriptLower) return@filter true
        val nameTokens = name.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        nameTokens.any { token ->
            token in tokenSet ||
                (token.length >= 5 && tokens.any { it.length >= 5 && levenshtein(it, token) <= 2 })
        }
    }
}

private fun merchantFromVoice(tokens: List<String>, transcriptLower: String): String? {
    merchantKeywords.firstOrNull { it in tokenSet(tokens) }?.let { return it }
    // "sabzi par" / "X par kharch"
    val parIndex = tokens.indexOf("par")
    if (parIndex > 0) return tokens[parIndex - 1]
    // "at swiggy" / "at the cafe"
    val atIndex = tokens.indexOf("at")
    if (atIndex >= 0) {
        val merchant = tokens.drop(atIndex + 1)
            .filter { it != "the" }
            .takeWhile { it !in listOf("ke", "ko", "par") && it !in unitWords && it !in scaleWords }
        if (merchant.isNotEmpty()) return merchant.take(3).joinToString(" ")
    }
    // "pizza ke 600"
    val keIndex = tokens.indexOf("ke")
    if (keIndex > 0) return tokens[keIndex - 1]
    return null
}

private fun tokenSet(tokens: List<String>): Set<String> = tokens.toSet()

private fun voiceDate(transcriptLower: String, tokens: List<String>, today: LocalDate): String {
    // Explicit "N tarikh" keeps the historical current-month clamp semantics.
    val tarikh = Regex("""(\d{1,2})\s*tarikh""").find(transcriptLower)
    if (tarikh != null) {
        val day = tarikh.groupValues[1].toIntOrNull()
        if (day != null) {
            val clamped = day.coerceIn(1, today.lengthOfMonth())
            return today.withDayOfMonth(clamped).toString()
        }
    }
    val isFuture = tokens.any { token -> futureStems.any { token.startsWith(it) } } || "tomorrow" in tokens
    return when {
        "day after tomorrow" in transcriptLower || "parso" in tokens -> today.plusDays(2).toString()
        "last week" in transcriptLower || "pichle hafte" in transcriptLower || "last hafte" in transcriptLower ->
            today.minusDays(7).toString()
        "last month" in transcriptLower || "pichle mahine" in transcriptLower ->
            today.minusMonths(1).toString()
        "yesterday" in tokens -> today.minusDays(1).toString()
        "kal" in tokens -> if (isFuture) today.plusDays(1).toString() else today.minusDays(1).toString()
        "tomorrow" in tokens -> today.plusDays(1).toString()
        else -> {
            // Ordinal / day-of-month ("23rd", "15 ko"): most recent such day, never in the future.
            val ordinal = Regex("""(\d{1,2})(?:st|nd|rd|th)\b""").find(transcriptLower)
                ?: Regex("""(\d{1,2})\s*(?:ko|date)\b""").find(transcriptLower)
            val day = ordinal?.groupValues?.get(1)?.toIntOrNull()
            if (day != null) {
                val clamped = day.coerceIn(1, 28)
                val thisMonth = today.withDayOfMonth(clamped.coerceAtMost(today.lengthOfMonth()))
                (if (clamped <= today.dayOfMonth) thisMonth else thisMonth.minusMonths(1)).toString()
            } else {
                today.toString()
            }
        }
    }
}

/**
 * Parse a voice transcript into review-drawer suggestions. Pure: callers load
 * contact names and group refs; this function never writes anything.
 */
fun parseVoice(
    transcript: String,
    contacts: List<String>,
    groups: List<GroupRef>,
    today: LocalDate = LocalDate.now(),
): VoiceParse {
    val tokens = tokenize(transcript)
    val lower = transcript.lowercase(Locale.US)
    val amount = findAmount(tokens)
    val hasCredit = tokens.any { token -> creditStems.any { token.startsWith(it) } }
    val hasDebit = tokens.any { token -> debitStems.any { token.startsWith(it) } }
    val direction = if (hasCredit && !hasDebit) "in" else "out"
    val matchedContacts = matchContacts(tokens, lower, contacts)
    val hasSplitWord = "split" in tokens
    val namedGroup = groups.firstOrNull { it.name.lowercase(Locale.US) in lower }
    fun groupContainsAll(group: GroupRef): Boolean {
        if (matchedContacts.isEmpty()) return false
        val members = group.memberNames.map { it.lowercase(Locale.US) }
        return matchedContacts.all { contact ->
            val c = contact.lowercase(Locale.US)
            members.any { it == c || it.startsWith(c) || c.startsWith(it) }
        }
    }
    val uniqueGroup = namedGroup ?: groups.filter { groupContainsAll(it) }.singleOrNull()
    val isSplit = hasSplitWord || (matchedContacts.size >= 2 && amountsBeforeSplit(transcript))
    val merchant = if (matchedContacts.isNotEmpty() && !isSplit) null else merchantFromVoice(tokens, lower)
    val contactName = if (matchedContacts.isNotEmpty() && !isSplit) matchedContacts.first() else null
    return VoiceParse(
        amount = amount,
        direction = direction,
        merchant = merchant,
        contactName = contactName,
        groupId = if (isSplit) uniqueGroup?.id else null,
        groupName = if (isSplit) uniqueGroup?.name else null,
        categoryHint = categoryHintFor(transcript),
        date = voiceDate(lower, tokens, today),
        isSplit = isSplit,
        splitPeople = if (isSplit) matchedContacts else emptyList(),
        needsGroupPick = isSplit && uniqueGroup == null,
        amountMissing = amount == null,
        note = if (isSplit && uniqueGroup == null && matchedContacts.isNotEmpty()) {
            "Split with ${matchedContacts.joinToString(", ")}"
        } else {
            null
        },
    )
}

private fun amountsBeforeSplit(transcript: String): Boolean {
    // Named-people split heuristics need a split hint somewhere; amounts alone
    // are handled by contacts everywhere else. Kept explicit: "split" word or
    // "saath" (with) + at least two matched people is decided by caller via isSplit.
    return "split" in transcript.lowercase(Locale.US) || "saath" in transcript.lowercase(Locale.US)
}
