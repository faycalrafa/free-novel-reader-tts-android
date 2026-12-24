package com.novelarrow.reader.data.importer

/** Tells the format of a file from its first bytes, then its name, then its MIME type. */
object BookFormats {

    private val extensions = mapOf(
        "pdf" to BookFormat.PDF, "epub" to BookFormat.EPUB, "mobi" to BookFormat.MOBI,
        "azw" to BookFormat.MOBI, "azw3" to BookFormat.MOBI, "prc" to BookFormat.MOBI,
        "fb2" to BookFormat.FB2, "docx" to BookFormat.DOCX, "odt" to BookFormat.ODT,
        "rtf" to BookFormat.RTF, "html" to BookFormat.HTML, "htm" to BookFormat.HTML,
        "xhtml" to BookFormat.HTML, "md" to BookFormat.MARKDOWN, "markdown" to BookFormat.MARKDOWN,
        "txt" to BookFormat.TEXT, "text" to BookFormat.TEXT,
    )

    private val mimeTypes = mapOf(
        "application/pdf" to BookFormat.PDF,
        "application/epub+zip" to BookFormat.EPUB,
        "application/x-mobipocket-ebook" to BookFormat.MOBI,
        "application/vnd.amazon.ebook" to BookFormat.MOBI,
        "application/x-fictionbook+xml" to BookFormat.FB2,
        "application/x-zip-compressed-fb2" to BookFormat.FB2,
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to BookFormat.DOCX,
        "application/vnd.oasis.opendocument.text" to BookFormat.ODT,
        "application/rtf" to BookFormat.RTF,
        "text/rtf" to BookFormat.RTF,
        "text/html" to BookFormat.HTML,
        "application/xhtml+xml" to BookFormat.HTML,
        "text/markdown" to BookFormat.MARKDOWN,
        "text/plain" to BookFormat.TEXT,
    )

    private val zipped = setOf(BookFormat.EPUB, BookFormat.DOCX, BookFormat.ODT, BookFormat.FB2)

    fun isTar(head: ByteArray): Boolean =
        head.size >= 262 && String(head, 257, 5, Charsets.ISO_8859_1) == "ustar"

    fun isGzip(head: ByteArray): Boolean =
        head.size >= 10 && head[0] == 0x1F.toByte() && head[1] == 0x8B.toByte()

    fun isZip(head: ByteArray): Boolean =
        head.size >= 4 && String(head, 0, 4, Charsets.ISO_8859_1).let { it == LOCAL_ENTRY || it == EMPTY_ZIP }

    /** The format of a book or chapter file that has this name, never [BookFormat.ARCHIVE]. */
    fun byName(name: String): BookFormat? {
        val lower = name.lowercase()
        return if (lower.endsWith(".fb2.zip")) BookFormat.FB2 else extensions[lower.substringAfterLast('.', "")]
    }

    fun detect(name: String?, mime: String?, head: ByteArray): BookFormat? {
        val start = String(head, 0, minOf(head.size, 8), Charsets.ISO_8859_1).removePrefix("\u00EF\u00BB\u00BF")
        if (start.startsWith("%PDF")) return BookFormat.PDF
        if (start.startsWith("{\\rtf")) return BookFormat.RTF
        if (head.size >= 68 && String(head, 60, 8, Charsets.ISO_8859_1) == "BOOKMOBI") return BookFormat.MOBI
        if (isGzip(head) || isTar(head)) return BookFormat.ARCHIVE
        val isZip = isZip(head)
        if (isZip) fromZip(head)?.let { return it }
        val named = byName(name.orEmpty()) ?: mimeTypes[mime.orEmpty().substringBefore(';').trim().lowercase()]
        return if (isZip) named?.takeIf { it in zipped } ?: BookFormat.ARCHIVE else named
    }

    /** Looks at the first entries. Books that are stored inside an archive have entries too, which do not count. */
    private fun fromZip(head: ByteArray): BookFormat? {
        val text = String(head, Charsets.ISO_8859_1)
        fun number(at: Int, bytes: Int) = (bytes - 1 downTo 0).fold(0L) { sum, i -> (sum shl 8) or (head[at + i].toLong() and 0xFF) }
        val names = mutableListOf<String>()
        var at = 0
        while (at >= 0 && at + 30 <= text.length && text.startsWith(LOCAL_ENTRY, at)) {
            val nameEnd = at + 30 + number(at + 26, 2).toInt()
            val data = nameEnd + number(at + 28, 2).toInt()
            if (data > text.length) break
            val name = text.substring(at + 30, nameEnd)
            if (name == "mimetype") {
                if (text.startsWith("application/epub+zip", data)) return BookFormat.EPUB
                if (text.startsWith("application/vnd.oasis.opendocument.text", data)) return BookFormat.ODT
            }
            names += name
            val size = number(at + 18, 4)
            val isSizeLater = number(at + 6, 2) and 8L != 0L || size == 0xFFFFFFFFL
            at = when {
                isSizeLater -> text.indexOf(LOCAL_ENTRY, data)
                data + size > text.length -> -1
                else -> data + size.toInt()
            }
        }
        return when {
            "META-INF/container.xml" in names -> BookFormat.EPUB
            "word/document.xml" in names -> BookFormat.DOCX
            "content.xml" in names -> BookFormat.ODT
            names.any { it.lowercase().endsWith(".fb2") } -> BookFormat.FB2
            else -> null
        }
    }

    private const val LOCAL_ENTRY = "PK\u0003\u0004"
    private const val EMPTY_ZIP = "PK\u0005\u0006"
}
