package com.novelarrow.reader.data.importer

/** A paragraph of a structured document. [level] is 0 for body text, else the heading level. */
data class TextBlock(val text: String, val level: Int = 0)

/** Cuts plain or structured text into chapters. */
object ChapterSplitter {

    private const val PART_CHARS = 18_000
    private const val HEADING_CHARS = 80

    private const val NUMBER =
        "(?:\\p{Nd}+|[IVXLC]+\\b|(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|" +
            "fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|" +
            "un|une|deux|trois|quatre|cinq|sept|huit|neuf|dix|premier|première)\\b|" +
            "(?:ال)?(?:أول|اول|أولى|ثاني|ثالث|رابع|خامس|سادس|سابع|ثامن|تاسع|عاشر|حادي|عشرون|ثلاثون|أربعون|خمسون)" +
            "(?:ة)?(?![\\p{L}]))"

    private val heading = Regex(
        "^(?:(?:chapter|part|prologue|epilogue|chapitre|partie|الفصل|فصل|الباب|الجزء|المقدمة|الخاتمة)" +
            "(?:\\s*$|\\s*[:.\\-–—]\\s*.*$|\\s+$NUMBER.*$)" +
            "|第\\s*[\\p{Nd}一二三四五六七八九十百千零〇两]+\\s*章.*$)",
        RegexOption.IGNORE_CASE,
    )

    private val sentenceEnd = setOf('.', '!', '?', '…', '"', '”', '»', '؟', '。', ':')

    fun isHeading(line: String): Boolean = line.length <= HEADING_CHARS && heading.matches(line)

    fun splitText(text: String): List<BookChapter> = splitParagraphs(paragraphs(text))

    /** Splits at level 1 headings, or level 2 when level 1 is only the book's title. */
    fun splitByHeadings(blocks: List<TextBlock>): List<BookChapter> {
        val level = splitLevel(blocks)
            ?: return splitParagraphs(blocks.map { it.text })
        val chapters = mutableListOf<BookChapter>()
        var title = ""
        var body = mutableListOf<String>()
        fun close() {
            if (body.isNotEmpty()) chapters += BookChapter(title, body)
            body = mutableListOf()
        }
        for (block in blocks) {
            if (block.level in 1..level) {
                close()
                title = block.text
            } else {
                body += block.text
            }
        }
        close()
        return chapters
    }

    fun splitLevel(blocks: List<TextBlock>): Int? {
        val ones = blocks.count { it.level == 1 }
        val twos = blocks.count { it.level == 2 }
        return when {
            ones >= 2 -> 1
            twos >= 2 -> 2
            ones == 1 -> 1
            twos == 1 -> 2
            else -> null
        }
    }

    /** Paragraphs without any structure: by heading lines if there are some, else by size. */
    fun splitParagraphs(paragraphs: List<String>): List<BookChapter> {
        if (paragraphs.count(::isHeading) >= 2) {
            return splitByHeadings(paragraphs.map { TextBlock(it, if (isHeading(it)) 1 else 0) })
        }
        val parts = mutableListOf<MutableList<String>>()
        var size = PART_CHARS
        for (paragraph in paragraphs) {
            if (size >= PART_CHARS) {
                parts.add(mutableListOf())
                size = 0
            }
            parts.last().add(paragraph)
            size += paragraph.length
        }
        if (parts.size > 1 && size < PART_CHARS / 4) {
            val rest = parts.removeAt(parts.lastIndex)
            parts.last().addAll(rest)
        }
        return parts.map { BookChapter("", it) }
    }

    /** One paragraph per line, except that lines wrapped at a fixed width are joined. */
    fun paragraphs(text: String): List<String> {
        val lines = text.split(Regex("\r\n|\r|\n")).map { it.trim() }
        val width = wrapWidth(lines)
        val result = mutableListOf<String>()
        val current = StringBuilder()
        fun close() {
            val paragraph = cleanText(current.toString())
            if (paragraph.isNotEmpty()) result += paragraph
            current.setLength(0)
        }
        for (line in lines) {
            if (line.isEmpty() || isHeading(line)) {
                close()
                current.append(line)
                if (line.isNotEmpty()) close()
                continue
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(line)
            if (width == null || line.length < width * 2 / 3) close()
        }
        close()
        return result
    }

    private fun wrapWidth(lines: List<String>): Int? {
        val lengths = lines.filter { it.isNotEmpty() }.map { it.length }.sorted()
        if (lengths.size < 5) return null
        val width = lengths[lengths.size * 95 / 100]
        if (width !in 40..100 || lengths[lengths.size / 2] < width * 7 / 10) return null
        val long = lines.filter { it.length >= width * 2 / 3 }
        val open = long.count { it.last() !in sentenceEnd }
        return width.takeIf { open * 2 > long.size }
    }
}
