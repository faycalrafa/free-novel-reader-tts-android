package com.novelarrow.reader.data.importer

import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import java.io.File

object OdtReader {

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("OdtReader", source) {
            ensureActive()
            ZipBook(source).use { zip -> read(zip, onProgress, ensureActive) }
        }

    private fun read(zip: ZipBook, onProgress: (Float) -> Unit, ensureActive: () -> Unit): Book {
        if (zip.xml("META-INF/manifest.xml")?.first("encryption-data") != null) {
            throw BookException(BookException.Reason.PROTECTED)
        }
        val content = zip.requireXml("content.xml")
        val body = content.first("body") ?: throw BookException(BookException.Reason.DAMAGED)
        body.allElements
            .filter { it.localName in setOf("note", "annotation", "tracked-changes") }
            .forEach { it.remove() }
        onProgress(0.4f)
        val paragraphs = body.allElements.filter { it.localName == "p" || it.localName == "h" }
        val blocks = paragraphs.mapIndexedNotNull { index, paragraph ->
            if (index % 200 == 0) {
                ensureActive()
                onProgress(0.4f + 0.6f * index / paragraphs.size)
            }
            val text = cleanText(text(paragraph))
            if (text.isEmpty()) return@mapIndexedNotNull null
            val heading = paragraph.localName == "h" &&
                paragraph.localAttr("outline-level").ifEmpty { "1" } == "1"
            TextBlock(text, if (heading) 1 else 0)
        }
        val meta = zip.xml("meta.xml")
        val chapters = ChapterSplitter.splitByHeadings(blocks)
        onProgress(1f)
        return bookOf(
            meta?.first("title")?.text().orEmpty(),
            (meta?.first("creator") ?: meta?.first("initial-creator"))?.text().orEmpty(),
            meta?.first("language")?.text().orEmpty(),
            chapters,
        )
    }

    private fun text(paragraph: Element): String {
        val text = StringBuilder()
        NodeTraversor.traverse({ node: Node, _: Int ->
            if (node is TextNode) {
                text.append(node.wholeText)
            } else if (node is Element && node.localName in setOf("s", "tab", "line-break")) {
                text.append(' ')
            }
        }, paragraph)
        return text.toString()
    }
}
