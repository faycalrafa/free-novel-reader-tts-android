package com.novelarrow.reader.data.importer

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.File
import java.net.URLDecoder

object EpubReader {

    private val fontObfuscation = setOf(
        "http://www.idpf.org/2008/embedding",
        "http://ns.adobe.com/pdf/enc#RC",
    )

    private val barePercent = Regex("%(?![0-9A-Fa-f]{2})")

    private class Item(val path: String, val type: String, val properties: String)

    private class TocEntry(val title: String, val path: String, val fragment: String)

    private class SpineFile(val path: String, val content: HtmlContent)

    fun read(source: File, onProgress: (Float) -> Unit = {}, ensureActive: () -> Unit = {}): Book =
        readingBook("EpubReader", source) { ZipBook(source).use { read(it, onProgress, ensureActive) } }

    private fun read(zip: ZipBook, onProgress: (Float) -> Unit, ensureActive: () -> Unit): Book {
        val opfPath = zip.requireXml("META-INF/container.xml").first("rootfile")?.localAttr("full-path")
            ?: throw BookException(BookException.Reason.DAMAGED)
        val opf = zip.requireXml(opfPath)
        val items = opf.all("item").associate {
            it.attr("id") to Item(resolve(opfPath, it.attr("href")).first, it.attr("media-type"), it.attr("properties"))
        }
        val spine = opf.all("itemref").mapNotNull { items[it.attr("idref")] }
        if (spine.isEmpty()) throw BookException(BookException.Reason.DAMAGED)
        checkProtection(zip, spine.map { it.path }.toSet())

        val covers = opf.all("reference")
            .filter { it.attr("type").equals("cover", ignoreCase = true) }
            .map { resolve(opfPath, it.attr("href")).first }
        val files = mutableListOf<SpineFile>()
        spine.forEachIndexed { index, item ->
            ensureActive()
            onProgress(index.toFloat() / spine.size)
            if ("nav" in item.properties.split(' ') || item.path in covers) return@forEachIndexed
            val bytes = zip.bytes(item.path) ?: return@forEachIndexed
            val content = HtmlBookReader.content(Jsoup.parse(TextDecoding.decode(bytes)))
            val isCover = item.path.substringAfterLast('/').startsWith("cover", ignoreCase = true) &&
                content.blocks.sumOf { it.text.length } < 200
            if (!isCover) files += SpineFile(item.path, content)
        }

        val toc = navToc(zip, items.values).ifEmpty { ncxToc(zip, opf.first("spine"), items) }
        val chapters = byToc(files, toc) ?: files.map { file ->
            val title = file.content.blocks.firstOrNull { it.level > 0 }?.text.orEmpty()
            chapter(title, file.content.blocks)
        }
        onProgress(1f)
        val metadata = opf.first("metadata")
        return bookOf(
            metadata?.first("title")?.text().orEmpty(),
            metadata?.all("creator").orEmpty().joinToString(", ") { it.text() },
            metadata?.first("language")?.text().orEmpty(),
            chapters,
        )
    }

    private fun checkProtection(zip: ZipBook, textFiles: Set<String>) {
        val encryption = zip.xml("META-INF/encryption.xml") ?: return
        for (data in encryption.all("EncryptedData")) {
            val algorithm = data.first("EncryptionMethod")?.attr("Algorithm").orEmpty()
            val uri = data.first("CipherReference")?.attr("URI").orEmpty()
            if (algorithm !in fontObfuscation && resolve("", uri).first in textFiles) {
                throw BookException(BookException.Reason.PROTECTED)
            }
        }
    }

    /** A null result means the table of contents points nowhere in the book. */
    private fun byToc(files: List<SpineFile>, toc: List<TocEntry>): List<BookChapter>? {
        val blocks = files.flatMap { it.content.blocks }
        val starts = mutableMapOf<String, Int>()
        var at = 0
        for (file in files) {
            starts[file.path] = at
            at += file.content.blocks.size
        }
        val byPath = files.associateBy { it.path }
        val marks = toc.mapNotNull { entry ->
            val file = byPath[entry.path] ?: return@mapNotNull null
            starts.getValue(entry.path) + (file.content.anchors[entry.fragment] ?: 0) to entry.title
        }.sortedBy { it.first }.distinctBy { it.first }
        if (marks.isEmpty()) return null
        val before = chapter("", blocks.subList(0, marks.first().first))
        return listOf(before) + marks.mapIndexed { index, (start, title) ->
            val end = marks.getOrNull(index + 1)?.first ?: blocks.size
            chapter(title, blocks.subList(start, end))
        }
    }

    /** The heading that repeats the title is not read twice. */
    private fun chapter(title: String, blocks: List<TextBlock>): BookChapter {
        val first = blocks.firstOrNull()
        val repeated = first != null && first.level > 0 && first.text.equals(title, ignoreCase = true)
        return BookChapter(title, blocks.drop(if (repeated) 1 else 0).map { it.text })
    }

    private fun navToc(zip: ZipBook, items: Collection<Item>): List<TocEntry> {
        val nav = items.firstOrNull { "nav" in it.properties.split(' ') } ?: return emptyList()
        val bytes = zip.bytes(nav.path) ?: return emptyList()
        val doc = Jsoup.parse(TextDecoding.decode(bytes))
        val navs = doc.select("nav")
        val toc = navs.firstOrNull { it.attr("epub:type") == "toc" } ?: navs.firstOrNull() ?: return emptyList()
        val list = toc.selectFirst("ol") ?: return emptyList()
        return list.children().filter { it.normalName() == "li" }.mapNotNull { li ->
            val link = li.selectFirst("a[href]") ?: return@mapNotNull null
            val label: Element = li.children().firstOrNull { it.normalName() in setOf("a", "span") } ?: link
            val (path, fragment) = resolve(nav.path, link.attr("href"))
            TocEntry(cleanText(label.text()), path, fragment)
        }
    }

    private fun ncxToc(zip: ZipBook, spine: Element?, items: Map<String, Item>): List<TocEntry> {
        val ncx = items[spine?.attr("toc")]
            ?: items.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
            ?: return emptyList()
        val map = zip.xml(ncx.path)?.first("navMap") ?: return emptyList()
        return map.childrenNamed("navPoint").mapNotNull { point ->
            val target = point.childrenNamed("content").firstOrNull()?.attr("src") ?: return@mapNotNull null
            val label = point.childrenNamed("navLabel").firstOrNull()?.text().orEmpty()
            val (path, fragment) = resolve(ncx.path, target)
            TocEntry(cleanText(label), path, fragment)
        }
    }

    /** Resolves a link found in [base] to a zip entry name and a fragment. */
    private fun resolve(base: String, href: String): Pair<String, String> {
        val target = decode(href.substringBefore('#'))
        val parts = mutableListOf<String>()
        val directory = base.substringBeforeLast('/', "")
        val full = if (target.isEmpty()) base else "$directory/$target"
        for (part in full.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        return parts.joinToString("/") to decode(href.substringAfter('#', ""))
    }

    /** A `%` that starts no escape stands for itself. */
    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B").replace(barePercent, "%25"), "UTF-8")
}
