package com.novelarrow.reader.data.importer

import org.jsoup.nodes.Element
import java.io.File

/** FictionBook, plain or zipped. */
object Fb2Reader {

    private val textTags = setOf("p", "v", "subtitle", "text-author")
    private val closing = Regex("</(?:[A-Za-z0-9]+:)?FictionBook\\s*>")

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("Fb2Reader", source) {
            ensureActive()
            val xml = TextDecoding.decode(bytes(source))
            // The XML parser accepts a cut off file, so the closing tag is the only sign.
            if (!closing.containsMatchIn(xml.takeLast(4096))) throw BookException(BookException.Reason.DAMAGED)
            onProgress(0.3f)
            val doc = parseXml(xml)
            val info = doc.first("title-info")
            val author = info?.first("author")
            val body = doc.all("body").firstOrNull { it.attr("name").isEmpty() }
                ?: throw BookException(BookException.Reason.NO_TEXT)
            val sections = body.childrenNamed("section")
            val chapters = if (sections.isEmpty()) {
                ChapterSplitter.splitParagraphs(paragraphs(body, null))
            } else {
                sections.mapIndexed { index, section ->
                    ensureActive()
                    onProgress(0.3f + 0.7f * index / sections.size)
                    val title = section.childrenNamed("title").firstOrNull()
                    BookChapter(cleanText(title?.text().orEmpty()), paragraphs(section, title))
                }
            }
            onProgress(1f)
            bookOf(
                info?.first("book-title")?.text().orEmpty(),
                listOf("first-name", "middle-name", "last-name", "nickname")
                    .take(if (author?.first("last-name") != null) 3 else 4)
                    .mapNotNull { author?.first(it)?.text()?.takeIf(String::isNotBlank) }
                    .joinToString(" "),
                info?.first("lang")?.text().orEmpty(),
                chapters,
            )
        }

    private fun bytes(source: File): ByteArray {
        val zipped = source.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
        if (!zipped) return readBounded(source)
        return ZipBook(source).use { zip ->
            val name = zip.names.singleOrNull { it.lowercase().endsWith(".fb2") }
            name?.let(zip::bytes) ?: throw BookException(BookException.Reason.DAMAGED)
        }
    }

    private fun paragraphs(section: Element, title: Element?): List<String> =
        section.allElements
            .filter { element -> element.localName in textTags && element.parents().none { it === title } }
            .map { cleanText(it.text()) }
            .filter { it.isNotEmpty() }
}
