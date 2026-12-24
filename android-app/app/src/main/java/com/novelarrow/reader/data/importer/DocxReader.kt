package com.novelarrow.reader.data.importer

import org.jsoup.nodes.Element
import java.io.File

object DocxReader {

    private val oleMark = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("DocxReader", source) {
            ensureActive()
            // Word wraps a password protected document in an OLE container instead of a zip.
            val head = source.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
            if (head.contentEquals(oleMark)) throw BookException(BookException.Reason.LOCKED)
            ZipBook(source).use { zip -> read(zip, onProgress, ensureActive) }
        }

    private fun read(zip: ZipBook, onProgress: (Float) -> Unit, ensureActive: () -> Unit): Book {
        val headings = headingStyles(zip)
        val document = zip.requireXml("word/document.xml")
        document.all("Fallback").forEach { it.remove() }
        onProgress(0.4f)
        val paragraphs = document.all("p")
        val blocks = paragraphs.mapIndexedNotNull { index, paragraph ->
            if (index % 200 == 0) {
                ensureActive()
                onProgress(0.4f + 0.6f * index / paragraphs.size)
            }
            val text = cleanText(text(paragraph))
            if (text.isEmpty()) return@mapIndexedNotNull null
            val properties = paragraph.childrenNamed("pPr").firstOrNull()
            val style = properties?.first("pStyle")?.localAttr("val")
            val heading = style in headings || properties?.first("outlineLvl")?.localAttr("val") == "0"
            TextBlock(text, if (heading) 1 else 0)
        }
        val core = zip.xml("docProps/core.xml")
        val chapters = ChapterSplitter.splitByHeadings(blocks)
        onProgress(1f)
        return bookOf(
            core?.first("title")?.text().orEmpty(),
            core?.first("creator")?.text().orEmpty(),
            core?.first("language")?.text().orEmpty(),
            chapters,
        )
    }

    /** Localized Word versions use their own style ids, which styles.xml describes. */
    private fun headingStyles(zip: ZipBook): Set<String> {
        val styles = zip.xml("word/styles.xml")?.all("style").orEmpty().filter { style ->
            val name = style.first("name")?.localAttr("val")?.lowercase()
            name == "heading 1" || name == "title" || style.first("outlineLvl")?.localAttr("val") == "0"
        }
        return setOf("Heading1", "Title") + styles.map { it.localAttr("styleId") }
    }

    private fun text(paragraph: Element): String {
        val text = StringBuilder()
        for (element in paragraph.allElements) {
            val name = element.localName
            if (name != "t" && name != "tab" && name != "br") continue
            // Text boxes nest paragraphs; each keeps its own text.
            if (element.parents().firstOrNull { it.localName == "p" } !== paragraph) continue
            when {
                name == "t" -> text.append(element.wholeText())
                element.parent()?.localName == "r" -> text.append(' ')
            }
        }
        return text.toString()
    }
}
