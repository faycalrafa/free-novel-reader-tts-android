package com.novelarrow.reader.data.importer

import kotlin.math.abs

/** Turns the lines of PDF pages into paragraphs. */
object PdfParagraphs {

    private const val EDGE_LINES = 3
    private const val LARGER_FONT = 1.15f

    private val digits = Regex("\\p{Nd}+")
    private val pageNumber = Regex("[\\s\\p{Punct}–—]*\\p{Nd}{1,4}[\\s\\p{Punct}–—]*")
    private val sentenceEnd = setOf('.', '!', '?', '…', ':', '؟', '。', '！', '？', '۔')
    private val closing = setOf('"', '\'', '”', '’', '»', '«', ')', ']', '』', '」')
    private val hyphens = setOf('-', '\u2010')

    private class Margins(val left: Float, val right: Float)

    /** Removes running headers, footers and page numbers. Works on the whole document at once. */
    fun withoutRunningLines(pages: List<List<PdfLine>>): List<List<PdfLine>> {
        val bodySize = median(pages.flatten().map { it.fontSize }) ?: return pages
        // In a short document the same line can open two pages by chance.
        val needed = maxOf(minOf(3, maxOf(2, pages.size)), (pages.size + 2) / 3)
        var current = pages
        repeat(EDGE_LINES) {
            val afterTop = dropEdge(current, needed, bodySize) { page -> page.minByOrNull { it.baseline } }
            current = dropEdge(afterTop, needed, bodySize) { page -> page.maxByOrNull { it.baseline } }
        }
        return current
    }

    private fun dropEdge(
        pages: List<List<PdfLine>>,
        needed: Int,
        bodySize: Float,
        edge: (List<PdfLine>) -> PdfLine?,
    ): List<List<PdfLine>> {
        val edges = pages.map(edge)
        val counts = edges.filterNotNull().groupingBy { withoutDigits(it.text) }.eachCount()
        return pages.mapIndexed { index, page ->
            val line = edges[index] ?: return@mapIndexed page
            val key = withoutDigits(line.text)
            val repeated = key.any { it.isLetter() } && counts.getValue(key) >= needed
            // A large lone number is a chapter heading.
            val number = pageNumber.matches(line.text) && line.fontSize < bodySize * LARGER_FONT
            if (repeated || number) page.filter { it !== line } else page
        }
    }

    private fun withoutDigits(text: String) = cleanText(text.replace(digits, " "))

    fun paragraphs(pages: List<List<PdfLine>>): List<String> {
        val pitch = linePitch(pages)
        val margins = pages.map { page ->
            page.groupBy { it.column }.mapValues { (_, lines) -> Margins(lines.minOf { it.left }, lines.maxOf { it.right }) }
        }
        val lines = pages.flatMapIndexed { index, page -> page.map { it to index } }
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (i in lines.indices) {
            val (line, page) = lines[i]
            val before = lines.getOrNull(i - 1)
            val starts = before == null || startsParagraph(
                Placed(before.first, margins[before.second].getValue(before.first.column), before.second),
                Placed(line, margins[page].getValue(line.column), page),
                lines.getOrNull(i + 1)?.let { (next, at) -> Placed(next, margins[at].getValue(next.column), at) },
                pitch,
            )
            if (starts) {
                add(result, current)
                current.append(line.text)
            } else {
                join(current, line.text)
            }
        }
        add(result, current)
        return result
    }

    private class Placed(val line: PdfLine, val margins: Margins, val page: Int) {
        val startGap = if (line.rtl) margins.right - line.right else line.left - margins.left
        val endGap = if (line.rtl) line.left - margins.left else margins.right - line.right
        val centered = startGap > 2 * line.fontSize && abs(startGap - endGap) < 2 * line.fontSize

        fun follows(other: Placed) = page == other.page && line.column == other.line.column
    }

    private fun startsParagraph(before: Placed, now: Placed, next: Placed?, pitch: Float): Boolean {
        val line = now.line
        val previous = before.line
        val em = line.fontSize
        if (em > previous.fontSize * LARGER_FONT || previous.fontSize > em * LARGER_FONT) return true
        if (now.follows(before)) {
            val distance = line.baseline - previous.baseline
            if (distance > pitch * em * 1.3f || distance < 0) return true
        }
        val indented = now.startGap > em * 0.8f
        if (indented && now.startGap - before.startGap > em * 0.8f) return true
        // Two one-line paragraphs in a row: the line after shows that this indent opens a paragraph.
        if (indented && next != null && next.follows(now) && next.line.fontSize == em &&
            now.startGap - next.startGap > em * 0.8f
        ) return true
        if (before.centered && !now.centered) return true
        if (!endsSentence(previous.text)) return false
        // The line was ended on purpose when the next word would still have fitted.
        val firstWord = line.text.substringBefore(' ').length + 1
        val wordWidth = firstWord * (line.right - line.left) / line.text.length
        return before.endGap > maxOf(em, wordWidth * 1.2f)
    }

    private fun endsSentence(text: String) = text.trimEnd { it in closing || it == ' ' }.lastOrNull() in sentenceEnd

    /** The usual distance between lines of one paragraph, in font sizes. */
    private fun linePitch(pages: List<List<PdfLine>>): Float {
        val distances = pages.flatMap { page ->
            page.zipWithNext().mapNotNull { (a, b) ->
                val distance = (b.baseline - a.baseline) / b.fontSize
                distance.takeIf { a.column == b.column && a.fontSize == b.fontSize && it in 0.8f..4f }
            }
        }.sorted()
        // Below the middle, because the distance between paragraphs counts too.
        return if (distances.isEmpty()) 1.5f else distances[distances.size * 3 / 10]
    }

    private fun median(values: List<Float>): Float? = values.sorted().getOrNull(values.size / 2)

    private fun add(result: MutableList<String>, current: StringBuilder) {
        val text = cleanText(current.toString().replace("\u00AD", ""))
        if (text.isNotEmpty()) result += text
        current.setLength(0)
    }

    private fun join(current: StringBuilder, next: String) {
        val last = current.lastOrNull()
        val first = next.firstOrNull() ?: return
        val hyphenated = last in hyphens && current.length > 1 && current[current.length - 2].isLetter()
        when {
            last == '\u00AD' || (hyphenated && first.isLowerCase()) -> current.setLength(current.length - 1)
            hyphenated -> Unit
            last != null && isIdeograph(last) && isIdeograph(first) -> Unit
            else -> current.append(' ')
        }
        current.append(next)
    }

    /** Chinese and Japanese are written without spaces. */
    private fun isIdeograph(c: Char) = Character.isIdeographic(c.code) || c in '\u3000'..'\u30FF' || c in '\uFF00'..'\uFFEF'
}
