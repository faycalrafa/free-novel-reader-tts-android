package com.novelarrow.reader.data.importer

import java.io.File

/** Plain text and Markdown. */
object TextBookReader {

    private val markdownHeading = Regex("^(#{1,6})\\s+(.*?)(?:\\s+#+)?$")
    private val listItem = Regex("^(?:[-*+]|\\d+[.)])\\s+(.*)$")
    private val rule = Regex("^(?:[-*_]\\s*){3,}$")
    private val link = Regex("!?\\[([^\\]]*)]\\([^)]*\\)")
    private val emphasis = Regex("\\*\\*|__|~~|`|(?<![\\p{L}\\p{N}])[*_]|[*_](?![\\p{L}\\p{N}])")

    fun read(
        source: File,
        onProgress: (Float) -> Unit = {},
        ensureActive: () -> Unit = {},
        markdown: Boolean = source.extension.lowercase() in setOf("md", "markdown"),
    ): Book = readingBook("TextBookReader", source) {
        ensureActive()
        val text = TextDecoding.decode(readBounded(source))
        val control = text.count { it < ' ' && it !in "\t\r\n\u000C" }
        if (control > text.length / 20) throw BookException(BookException.Reason.DAMAGED)
        onProgress(0.5f)
        ensureActive()
        val book = if (markdown) markdownBook(text) else bookOf("", "", "", ChapterSplitter.splitText(text))
        onProgress(1f)
        book
    }

    private fun markdownBook(text: String): Book {
        val blocks = mutableListOf<TextBlock>()
        val current = StringBuilder()
        fun close() {
            val paragraph = cleanText(current.toString())
            if (paragraph.isNotEmpty()) blocks += TextBlock(paragraph)
            current.setLength(0)
        }
        fun plain(line: String) = line.replace(link, "$1").replace(emphasis, "")
        for (raw in text.split(Regex("\r\n|\r|\n"))) {
            val line = raw.trim().trimStart('>').trim()
            val heading = markdownHeading.find(line)
            val item = listItem.find(line)
            when {
                line.isEmpty() || line.startsWith("```") || rule.matches(line) -> close()
                heading != null -> {
                    close()
                    blocks += TextBlock(cleanText(plain(heading.groupValues[2])), heading.groupValues[1].length)
                }
                else -> {
                    if (item != null) close()
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(plain(item?.groupValues?.get(1) ?: line))
                }
            }
        }
        close()
        val title = blocks.singleOrNull { it.level == 1 }?.text.orEmpty()
        return bookOf(title, "", "", ChapterSplitter.splitByHeadings(blocks))
    }
}
