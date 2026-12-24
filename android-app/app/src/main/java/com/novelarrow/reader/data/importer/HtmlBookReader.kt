package com.novelarrow.reader.data.importer

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import java.io.File

/** The paragraphs of an HTML page; [anchors] maps an element id to the paragraph it starts at. */
data class HtmlContent(val blocks: List<TextBlock>, val anchors: Map<String, Int>)

object HtmlBookReader {

    private val blockTags = setOf(
        "address", "article", "aside", "blockquote", "body", "br", "center", "dd", "div", "dl", "dt",
        "figcaption", "figure", "footer", "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "li",
        "main", "ol", "p", "pre", "section", "table", "td", "th", "tr", "ul",
    )
    private val skippedTags = setOf("head", "script", "style", "noscript", "nav", "template", "svg", "rt", "rp")
    private val headingTag = Regex("h[1-6]")

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("HtmlBookReader", source) {
            ensureActive()
            val html = TextDecoding.decode(readBounded(source))
            if (isCutOff(html)) throw BookException(BookException.Reason.DAMAGED)
            onProgress(0.3f)
            val doc = Jsoup.parse(html)
            ensureActive()
            val blocks = content(doc).blocks
            val chapters = ChapterSplitter.splitByHeadings(blocks)
            onProgress(1f)
            bookOf(
                doc.title(),
                doc.selectFirst("meta[name=author]")?.attr("content").orEmpty(),
                doc.selectFirst("html")?.attr("lang").orEmpty(),
                chapters,
            )
        }

    private fun isCutOff(html: String): Boolean {
        if (html.lastIndexOf('<') > html.lastIndexOf('>')) return true
        return html.contains("<html", ignoreCase = true) &&
            !html.contains("</html", ignoreCase = true) && !html.contains("</body", ignoreCase = true)
    }

    fun content(doc: Document): HtmlContent {
        val blocks = mutableListOf<TextBlock>()
        val anchors = mutableMapOf<String, Int>()
        val text = StringBuilder()
        var level = 0
        var skipped = 0
        fun close() {
            val paragraph = cleanText(text.toString())
            if (paragraph.isNotEmpty()) blocks += TextBlock(paragraph, level)
            text.setLength(0)
        }
        val visitor = object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                if (node is Element && node.normalName() in skippedTags) skipped++
                if (skipped > 0) return
                if (node is TextNode) text.append(node.wholeText)
                if (node !is Element) return
                val tag = node.normalName()
                if (tag in blockTags) close()
                if (headingTag.matches(tag)) level = tag[1].digitToInt()
                val id = node.id().ifEmpty { if (tag == "a") node.attr("name") else "" }
                if (id.isNotEmpty()) anchors.putIfAbsent(id, blocks.size)
            }

            override fun tail(node: Node, depth: Int) {
                if (node !is Element) return
                val tag = node.normalName()
                if (tag in skippedTags) {
                    skipped--
                    return
                }
                if (skipped > 0) return
                // A line break inside a heading keeps it one heading.
                if (tag in blockTags && !(tag == "br" && level > 0)) close()
                if (headingTag.matches(tag)) level = 0
            }
        }
        NodeTraversor.traverse(visitor, doc.body())
        close()
        return HtmlContent(blocks, anchors)
    }
}
