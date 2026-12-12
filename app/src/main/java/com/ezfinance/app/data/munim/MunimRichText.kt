package com.ezfinance.app.data.munim

import kotlinx.serialization.json.Json

/** Blocks of the GFM-subset answer renderer (mock contract in munim-providers.md). */
sealed interface RichBlock {
    data class Paragraph(val text: String) : RichBlock
    data class Heading(val text: String) : RichBlock
    data class Bullets(val items: List<String>) : RichBlock
    data class Ordered(val items: List<String>) : RichBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : RichBlock
    data class Code(val text: String) : RichBlock
    data class Quote(val text: String) : RichBlock
}

private val prettyJson = Json { ignoreUnknownKeys = true; prettyPrint = true }

/**
 * Parses a model answer into renderable blocks. Defensive by design: models
 * are instructed to use Markdown tables, but raw JSON (pretty code block),
 * raw CSV blocks and fenced csv are formatted too. Pure text in/out — the
 * Compose layer renders it natively, so model output can never inject markup.
 */
fun parseRichText(raw: String): List<RichBlock> {
    val trimmed = raw.trim()
    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
        runCatching { prettyJson.parseToJsonElement(trimmed) }
            .onSuccess { element ->
                return listOf(RichBlock.Code(prettyJson.encodeToString(element)))
            }
    }
    val lines = raw.split("\n")
    val blocks = mutableListOf<RichBlock>()
    val para = mutableListOf<String>()
    fun flushPara() {
        if (para.isNotEmpty()) {
            blocks += RichBlock.Paragraph(para.joinToString("\n"))
            para.clear()
        }
    }
    fun isSeparator(s: String): Boolean =
        Regex("""^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)+\|?\s*$""").matches(s) ||
            Regex("""^\s*\|?\s*:?-{2,}:?\s*\|?\s*$""").matches(s)
    fun mdCells(s: String): List<String> =
        s.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
    fun csvCells(s: String): List<String> = s.split(",").map { it.trim() }
    fun isCsvLine(s: String): Boolean {
        val cells = csvCells(s)
        return cells.size >= 3 && cells.all { it.isNotEmpty() && it.length < 60 } &&
            !s.trim().endsWith(".") && !s.trim().endsWith("!") && !s.trim().endsWith("?") &&
            !s.contains("|")
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val fence = Regex("""^\s*```(\w*)\s*$""").find(line)
        if (fence != null) {
            flushPara()
            val lang = fence.groupValues[1]
            val buf = mutableListOf<String>()
            i++
            while (i < lines.size && !Regex("""^\s*```\s*$""").matches(lines[i])) {
                buf += lines[i]; i++
            }
            i++
            if (lang == "csv" && buf.size >= 2) {
                blocks += RichBlock.Table(csvCells(buf[0]), buf.drop(1).map(::csvCells))
            } else {
                blocks += RichBlock.Code(buf.joinToString("\n"))
            }
            continue
        }
        if (line.contains("|") && i + 1 < lines.size && isSeparator(lines[i + 1])) {
            flushPara()
            val head = mdCells(line)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size && lines[i].contains("|") && lines[i].isNotBlank()) {
                rows += mdCells(lines[i]); i++
            }
            blocks += RichBlock.Table(head, rows)
            continue
        }
        val heading = Regex("""^\s{0,3}(#{1,3})\s+(.*)$""").find(line)
        if (heading != null) {
            flushPara()
            blocks += RichBlock.Heading(heading.groupValues[2].trim())
            i++; continue
        }
        if (Regex("""^\s*[-*]\s+""").containsMatchIn(line)) {
            flushPara()
            val items = mutableListOf<String>()
            while (i < lines.size && Regex("""^\s*[-*]\s+""").containsMatchIn(lines[i])) {
                items += Regex("""^\s*[-*]\s+""").replace(lines[i], ""); i++
            }
            blocks += RichBlock.Bullets(items)
            continue
        }
        if (Regex("""^\s*\d+[.)]\s+""").containsMatchIn(line)) {
            flushPara()
            val items = mutableListOf<String>()
            while (i < lines.size && Regex("""^\s*\d+[.)]\s+""").containsMatchIn(lines[i])) {
                items += Regex("""^\s*\d+[.)]\s+""").replace(lines[i], ""); i++
            }
            blocks += RichBlock.Ordered(items)
            continue
        }
        if (Regex("""^\s*>\s?""").containsMatchIn(line)) {
            flushPara()
            blocks += RichBlock.Quote(Regex("""^\s*>\s?""").replace(line, ""))
            i++; continue
        }
        if (line.isBlank()) { flushPara(); i++; continue }
        if (isCsvLine(line)) {
            var j = i
            val width = csvCells(line).size
            while (j < lines.size && isCsvLine(lines[j]) && csvCells(lines[j]).size == width) j++
            if (j - i >= 3) {
                flushPara()
                val buf = lines.subList(i, j)
                blocks += RichBlock.Table(csvCells(buf[0]), buf.drop(1).map(::csvCells))
                i = j; continue
            }
        }
        para += line.trim(); i++
    }
    flushPara()
    return blocks.ifEmpty { listOf(RichBlock.Paragraph(raw)) }
}
