package com.ezfinance.app.data.munim

/** Pre-send token estimate for an image: pixels / 750 (provider-docs heuristic). */
fun estimateImageTokens(width: Int, height: Int): Int =
    maxOf(1, (width.toLong() * height.toLong() / 750L).toInt())

/** Pre-send token estimate for text: ~4 chars per token. */
fun estimateTextTokens(text: String): Int =
    maxOf(1, (text.length + 3) / 4)

/** Minimal quote-aware delimited-text parser (CSV/TSV). */
fun parseDelimited(text: String, delimiter: Char = ','): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var inQuotes = false
    fun endCell() {
        row += cell.toString()
        cell.clear()
    }
    fun endRow() {
        endCell()
        rows += row
        row = mutableListOf()
    }
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            inQuotes && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                cell.append('"'); i++
            }
            c == '"' -> inQuotes = !inQuotes
            !inQuotes && c == delimiter -> endCell()
            !inQuotes && c == '\n' -> endRow()
            !inQuotes && c == '\r' -> Unit
            else -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows.filter { fields -> fields.any { it.isNotBlank() } }
}

/**
 * Rows → compact Markdown table (C3 usefulness pass): header row first,
 * at most [maxRows] data rows and [maxChars] total chars.
 */
fun rowsToMarkdownTable(rows: List<List<String>>, maxRows: Int = 200, maxChars: Int = 12_000): String {
    if (rows.isEmpty()) return ""
    fun esc(value: String): String = value.replace("\n", " ").replace("|", "\\|").trim()
    val header = rows.first()
    val width = header.size
    val headLine = "| " + header.map(::esc).joinToString(" | ") + " |"
    val separator = "| " + List(width) { "---" }.joinToString(" | ") + " |"
    val out = StringBuilder(headLine).append("\n").append(separator)
    var taken = 0
    for (rawRow in rows.drop(1)) {
        if (taken >= maxRows) break
        val cells = List(width) { index -> esc(rawRow.getOrElse(index) { "" }) }
        val line = "\n| " + cells.joinToString(" | ") + " |"
        if (out.length + line.length > maxChars && taken > 0) break
        out.append(line)
        taken++
    }
    return out.toString()
}

fun csvTextToMarkdown(text: String, delimiter: Char = ','): String =
    rowsToMarkdownTable(parseDelimited(text, delimiter))

private val numericEntity = Regex("""&#(\d+);""")
private val hexEntity = Regex("""&#[xX]([0-9a-fA-F]+);""")

private fun xmlUnescape(value: String): String =
    value.replace(hexEntity) { it.groupValues[1].toIntOrNull(16)?.let { c -> c.toChar().toString() } ?: it.value }
        .replace(numericEntity) { it.groupValues[1].toIntOrNull()?.let { c -> c.toChar().toString() } ?: it.value }
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

private fun columnIndex(ref: String): Int {
    val letters = ref.takeWhile { it.isLetter() }.uppercase()
    if (letters.isEmpty()) return -1
    return letters.fold(0) { acc, c -> acc * 26 + (c - 'A' + 1) } - 1
}

/**
 * Minimal XLSX reader over already-unzipped XML (no POI dependency):
 * shared strings + first worksheet rows → cell matrix. Tolerant of
 * `t="s"` (shared), inline strings and plain numbers.
 */
fun parseXlsxEntries(sharedStringsXml: String?, sheetXml: String): List<List<String>> {
    val shared = if (sharedStringsXml == null) {
        emptyList()
    } else {
        Regex("""<t[^>]*>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(sharedStringsXml).map { xmlUnescape(it.groupValues[1]) }.toList()
    }
    val rows = mutableListOf<List<String>>()
    val rowRegex = Regex("""<row\b[^>]*>(.*?)</row>""", RegexOption.DOT_MATCHES_ALL)
    val cellRegex = Regex("""<c\s+([^>]*)>(.*?)</c>""", RegexOption.DOT_MATCHES_ALL)
    for (rowMatch in rowRegex.findAll(sheetXml)) {
        val cells = mutableMapOf<Int, String>()
        var maxCol = -1
        for (cellMatch in cellRegex.findAll(rowMatch.groupValues[1])) {
            val attrs = cellMatch.groupValues[1]
            val body = cellMatch.groupValues[2]
            val ref = Regex("""\br="([A-Z]+\d+)\"""").find(attrs)?.groupValues?.get(1).orEmpty()
            val col = columnIndex(ref).takeIf { it >= 0 } ?: (maxCol + 1)
            val type = Regex("""\bt="([^"]+)\"""").find(attrs)?.groupValues?.get(1).orEmpty()
            val value = when (type) {
                "s" -> Regex("""<v>(.*?)</v>""").find(body)?.groupValues?.get(1)?.toIntOrNull()
                    ?.let { shared.getOrNull(it) }.orEmpty()
                "inlineStr", "str" -> Regex("""<t[^>]*>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
                    .find(body)?.groupValues?.get(1)?.let(::xmlUnescape).orEmpty()
                else -> Regex("""<v>(.*?)</v>""").find(body)?.groupValues?.get(1)?.let(::xmlUnescape).orEmpty()
            }
            cells[col] = value
            if (col > maxCol) maxCol = col
        }
        if (maxCol >= 0) {
            rows += List(maxCol + 1) { col -> cells[col].orEmpty() }
        }
    }
    return rows.filter { row -> row.any { it.isNotBlank() } }
}

/** DOCX document.xml → plain text (paragraphs joined by newlines). */
fun extractDocxText(documentXml: String): String {
    val paragraphRegex = Regex("""<w:p\b[^>]*>(.*?)</w:p>""", RegexOption.DOT_MATCHES_ALL)
    val textRegex = Regex("""<w:t[^>]*>(.*?)</w:t>""", RegexOption.DOT_MATCHES_ALL)
    return paragraphRegex.findAll(documentXml)
        .map { match -> textRegex.findAll(match.groupValues[1]).joinToString("") { xmlUnescape(it.groupValues[1]) } }
        .filter { it.isNotBlank() }
        .joinToString("\n")
}
