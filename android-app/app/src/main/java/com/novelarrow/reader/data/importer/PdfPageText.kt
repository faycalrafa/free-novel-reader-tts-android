package com.novelarrow.reader.data.importer

import com.tom_roush.pdfbox.contentstream.operator.markedcontent.BeginMarkedContentSequence
import com.tom_roush.pdfbox.contentstream.operator.markedcontent.BeginMarkedContentSequenceWithProperties
import com.tom_roush.pdfbox.contentstream.operator.markedcontent.EndMarkedContentSequence
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.text.Bidi
import java.text.Normalizer
import kotlin.math.abs

/** [column] is 0 for lines over the full width, else the reading position of the column on the page. */
data class PdfLine(
    val text: String,
    val left: Float,
    val right: Float,
    val top: Float,
    val height: Float,
    val fontSize: Float,
    val rtl: Boolean = false,
    val column: Int = 0,
) {
    val baseline: Float get() = top + height
}

/**
 * The lines of one page in reading order. PDFBox only delivers the glyphs: its own line building turns
 * the words of right-to-left lines around and loses vowel marks of Arabic.
 */
class PdfPageText : PDFTextStripper() {

    private class Glyph(
        var text: String,
        val left: Float,
        val right: Float,
        val baseline: Float,
        val size: Float,
        val space: Float,
        val direction: Float,
    ) {
        val middle get() = (left + right) / 2
    }

    /** Glyphs from [start] on stand for [text], which the file states itself. */
    private class Span(val text: String?, val start: Int)

    private val glyphs = mutableListOf<Glyph>()
    private val spans = ArrayDeque<Span>()

    init {
        sortByPosition = true
        // processPage is called directly, before the page counter of PDFBox starts.
        startPage = 0
        addOperator(BeginMarkedContentSequence())
        addOperator(BeginMarkedContentSequenceWithProperties())
        addOperator(EndMarkedContentSequence())
    }

    fun lines(page: PDPage): List<PdfLine> {
        glyphs.clear()
        spans.clear()
        processPage(page)
        val direction = glyphs.groupingBy { it.direction }.eachCount().maxByOrNull { it.value }?.key ?: return emptyList()
        val letters = attachMarks(glyphs.filter { it.direction == direction })
        glyphs.clear()
        val rtl = isRtl(letters.map { it.text })
        return columns(letters, rtl).flatMap { (column, part) -> rows(part).mapNotNull { line(it, rtl, column) } }
    }

    override fun processTextPosition(text: TextPosition) {
        val letters = baseLetters(text.unicode ?: return)
        val size = abs(text.yScale)
        if (letters.isEmpty() || size <= 0f || isSlanted(text)) return
        val left = text.xDirAdj
        glyphs += Glyph(letters, left, left + abs(text.widthDirAdj), text.yDirAdj, size, text.widthOfSpace, text.dir)
    }

    override fun writePage() = Unit

    override fun beginMarkedContentSequence(tag: COSName?, properties: COSDictionary?) {
        spans += Span(properties?.getString(COSName.ACTUAL_TEXT)?.let(::baseLetters), glyphs.size)
    }

    /** One letter with its marks can be several glyphs, some without a character of their own. */
    override fun endMarkedContentSequence() {
        val span = spans.removeLastOrNull() ?: return
        val text = span.text ?: return
        if (span.start >= glyphs.size || text.isBlank() || text.length > MAX_CLUSTER || text.any { it.isWhitespace() }) return
        // A bracket keeps the shape that was drawn; logicalOrder turns it around later.
        if (text.length == 1 && text in MIRRORED) return
        val drawn = glyphs.subList(span.start, glyphs.size)
        val base = drawn.filterNot { it.text.all(::isMark) }.ifEmpty { drawn.toList() }
        val first = base.first()
        val whole = Glyph(
            text, base.minOf { it.left }, base.maxOf { it.right }, first.baseline, first.size, first.space, first.direction,
        )
        drawn.clear()
        glyphs += whole
    }

    /** Watermarks written across the page. */
    private fun isSlanted(position: TextPosition): Boolean {
        val matrix = position.textMatrix
        return minOf(abs(matrix.shearY), abs(matrix.scaleX)) > 0.1f * abs(position.yScale)
    }

    /** Vowel marks are glyphs of their own; each belongs to the letter it stands over. */
    private fun attachMarks(glyphs: List<Glyph>): List<Glyph> {
        val (marks, letters) = glyphs.partition { glyph -> glyph.text.all(::isMark) }
        val bases = letters.filter { it.text.isNotBlank() }
        val found = mutableMapOf<Glyph, StringBuilder>()
        for (mark in marks) {
            val base = bases
                .filter { abs(it.baseline - mark.baseline) < it.size * 0.8f }
                .minByOrNull { base ->
                    val outside = maxOf(base.left - mark.middle, mark.middle - base.right, 0f)
                    outside * 100 + abs(base.middle - mark.middle)
                } ?: continue
            found.getOrPut(base) { StringBuilder() }.append(mark.text)
        }
        for ((base, text) in found) {
            // Doubling is written before the vowel, whatever order the file draws them in.
            val ordered = text.toList().distinct().sortedBy { it != SHADDA }.joinToString("")
            base.text = if (ordered.length == 1) Normalizer.normalize(base.text + ordered, Normalizer.Form.NFC) else base.text + ordered
        }
        return letters
    }

    private fun rows(glyphs: List<Glyph>): List<List<Glyph>> {
        val rows = mutableListOf<MutableList<Glyph>>()
        for (glyph in glyphs.sortedBy { it.baseline }) {
            val first = rows.lastOrNull()?.first()
            if (first != null && glyph.baseline - first.baseline <= 0.45f * maxOf(first.size, glyph.size)) {
                rows.last() += glyph
            } else {
                rows += mutableListOf(glyph)
            }
        }
        return rows.map { row -> row.sortedBy { it.left } }
    }

    /** Parts of the page in reading order. Lines across the gutter separate what is above and below. */
    private fun columns(glyphs: List<Glyph>, rtl: Boolean): List<Pair<Int, List<Glyph>>> {
        val rows = rows(glyphs.filter { it.text.isNotBlank() })
        val gutter = gutter(rows) ?: return listOf(0 to glyphs)
        val parts = mutableListOf<Pair<Int, List<Glyph>>>()
        var left = mutableListOf<Glyph>()
        var right = mutableListOf<Glyph>()
        fun close() {
            parts += 1 to if (rtl) right else left
            parts += 2 to if (rtl) left else right
            left = mutableListOf()
            right = mutableListOf()
        }
        for (row in rows) {
            if (segments(row).any { gutter in it }) {
                close()
                parts += 0 to row
            } else {
                row.forEach { if (it.middle < gutter) left += it else right += it }
            }
        }
        close()
        return parts.filter { it.second.isNotEmpty() }
    }

    /** The middle of a clear vertical gap with real text on both sides, else null. */
    private fun gutter(rows: List<List<Glyph>>): Float? {
        if (rows.size < MIN_COLUMN_ROWS) return null
        val all = rows.flatten()
        val start = all.minOf { it.left }
        val width = all.maxOf { it.right } - start
        val segments = rows.map(::segments)
        val free = (30..70).map { start + width * it / 100 }.map { x -> x to segments.count { row -> row.any { x in it } } }
        val crossing = free.minOf { it.second }
        if (crossing > rows.size * 15 / 100) return null
        val best = free.filter { it.second == crossing }.map { it.first }
        val x = best[best.size / 2]
        val sides = segments.filter { row -> row.none { x in it } }.flatten().partition { it.endInclusive < x }.toList()
        val chars = sides.map { side -> all.count { glyph -> side.any { glyph.middle in it } } }
        val clear = sides.all { side ->
            side.size >= MIN_COLUMN_ROWS && side.maxOf { it.endInclusive } - side.minOf { it.start } > width / 4
        }
        return x.takeIf { clear && chars.min() * 3 >= chars.max() }
    }

    /** Stretches of a row without a gap wider than one letter height. */
    private fun segments(row: List<Glyph>): List<ClosedFloatingPointRange<Float>> {
        val result = mutableListOf<ClosedFloatingPointRange<Float>>()
        for (glyph in row) {
            val last = result.lastOrNull()
            if (last != null && glyph.left - last.endInclusive < glyph.size) {
                result[result.lastIndex] = last.start..maxOf(last.endInclusive, glyph.right)
            } else {
                result += glyph.left..glyph.right
            }
        }
        return result
    }

    private fun line(row: List<Glyph>, pageRtl: Boolean, column: Int): PdfLine? {
        val cells = mutableListOf<String>()
        var last: Glyph? = null
        for (glyph in row) {
            if (glyph.text.isBlank()) {
                if (cells.isNotEmpty() && cells.last() != " ") cells += " "
                continue
            }
            val before = last
            if (before != null) {
                // Bold text is sometimes printed twice with a tiny shift.
                if (glyph.text == before.text && glyph.left - before.left < (before.right - before.left) * 0.3f) continue
                val wordGap = (glyph.space * 0.5f).coerceIn(glyph.size * 0.12f, glyph.size * 0.2f)
                if (glyph.left - before.right > wordGap && cells.last() != " ") cells += " "
            }
            cells += glyph.text
            last = glyph
        }
        val printed = row.filter { it.text.isNotBlank() }
        if (printed.isEmpty()) return null
        val rtl = cells.any(::hasRtl) && (pageRtl || isRtl(cells))
        val height = printed.maxOf { it.size }
        val baseline = printed.groupingBy { it.baseline }.eachCount().maxBy { it.value }.key
        return PdfLine(
            text = cleanText(logicalOrder(cells, rtl)),
            left = printed.first().left,
            right = printed.maxOf { it.right },
            top = baseline - height,
            height = height,
            fontSize = printed.map { it.size }.sorted()[printed.size / 2],
            rtl = rtl,
            column = column,
        ).takeIf { it.text.isNotEmpty() }
    }
}

// Outside the class, so that it does not need PDFBox to be ready.
private const val MIN_COLUMN_ROWS = 8
private const val MAX_CLUSTER = 16
private const val SHADDA = '\u0651'
private const val MIRRORED = "()[]{}<>«»‹›"

private fun isMark(c: Char) = Character.getType(c) == Character.NON_SPACING_MARK.toInt()

private val latinLigatures = mapOf('ﬀ' to "ff", 'ﬁ' to "fi", 'ﬂ' to "fl", 'ﬃ' to "ffi", 'ﬄ' to "ffl", 'ﬅ' to "st", 'ﬆ' to "st")

/** Presentation forms become the letters they show; nothing else is normalized. */
internal fun baseLetters(text: String): String = buildString {
    for (c in text) {
        when {
            c == '\uFEFF' || c == '\u0000' || c == '\u200B' || c in '\u200D'..'\u200F' || c in '\u202A'..'\u202E' -> Unit
            c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFE' -> {
                val letters = Normalizer.normalize(c.toString(), Normalizer.Form.NFKC)
                // Marks shown alone are carried by a space.
                append(if (letters.length > 1 && letters.drop(1).all(::isMark)) letters.trim() else letters)
            }
            c in latinLigatures -> append(latinLigatures.getValue(c))
            c.isISOControl() -> append(' ')
            else -> append(c)
        }
    }
}

private fun isRtlLetter(c: Char) = when (Character.getDirectionality(c)) {
    Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
    else -> false
}

private fun hasRtl(cell: String) = cell.any(::isRtlLetter)

private fun isRtl(cells: List<String>): Boolean {
    val rtl = cells.sumOf { cell -> cell.count(::isRtlLetter) }
    return rtl > cells.sumOf { cell -> cell.count { it.isLetter() } } / 2
}

/** Turns cells in the order they stand on the page, left to right, into the order they are read. */
internal fun logicalOrder(cells: List<String>, rtl: Boolean): String {
    if (!rtl && cells.none(::hasRtl)) return cells.joinToString("")
    val classes = cells.map { if (it[0].isSurrogate()) 'a' else it[0] }.joinToString("")
    val bidi = Bidi(classes, if (rtl) Bidi.DIRECTION_RIGHT_TO_LEFT else Bidi.DIRECTION_LEFT_TO_RIGHT)
    val levels = ByteArray(cells.size) { bidi.getLevelAt(it).toByte() }
    val ordered = Array<Any>(cells.size) { if (levels[it] % 2 == 1) mirrored(cells[it]) else cells[it] }
    Bidi.reorderVisually(levels, 0, ordered, 0, ordered.size)
    return ordered.joinToString("")
}

private fun mirrored(cell: String): String {
    val at = if (cell.length == 1) MIRRORED.indexOf(cell) else -1
    return if (at < 0) cell else MIRRORED[at xor 1].toString()
}
