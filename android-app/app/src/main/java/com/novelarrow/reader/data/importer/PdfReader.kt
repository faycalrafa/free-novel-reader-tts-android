package com.novelarrow.reader.data.importer

import android.content.Context
import com.novelarrow.reader.util.AppLogger
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.IdentityHashMap
import java.util.UUID

/** [pages] has one entry per chapter of [book]: it names the chapters that have no title. */
data class PdfBook(val book: Book, val pages: List<PageRange>)

object PdfReader {

    private const val TAG = "PdfReader"
    private const val MIN_LETTERS = 20
    private const val MAX_OUTLINE_ENTRIES = 10_000
    private const val MAX_OUTLINE_DEPTH = 4
    private const val MIN_FREE_BYTES = 1024L * 1024
    private const val TAIL_BYTES = 16 * 1024

    fun read(
        context: Context,
        source: File,
        onProgress: (Float) -> Unit = {},
        ensureActive: () -> Unit = {},
    ): PdfBook {
        if (!PDFBoxResourceLoader.isReady()) PDFBoxResourceLoader.init(context)
        val scratch = File(context.cacheDir, "pdf-${UUID.randomUUID()}")
        var pages = emptyList<PageRange>()
        try {
            val book = readingBook(TAG, source) {
                if (isCutOff(source)) throw BookException(BookException.Reason.DAMAGED)
                if (!scratch.mkdirs()) throw BookException(BookException.Reason.NO_SPACE)
                open(source, scratch).use { document ->
                    val (book, ranges) = read(document, onProgress, ensureActive)
                    pages = ranges
                    book
                }
            }
            return PdfBook(book, pages)
        } finally {
            if (!scratch.deleteRecursively()) AppLogger.w(TAG, "Temporary PDF files were not deleted")
        }
    }

    /** PDFBox repairs an incomplete download by guessing, which would leave out text without a word. */
    private fun isCutOff(source: File): Boolean = RandomAccessFile(source, "r").use { file ->
        val tail = ByteArray(minOf(file.length(), TAIL_BYTES.toLong()).toInt())
        file.seek(file.length() - tail.size)
        file.readFully(tail)
        val text = String(tail, Charsets.ISO_8859_1)
        "startxref" !in text && "%%EOF" !in text
    }

    private fun open(source: File, scratch: File): PDDocument = try {
        PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly().setTempDir(scratch))
    } catch (e: InvalidPasswordException) {
        throw BookException(BookException.Reason.LOCKED, e)
    } catch (e: IOException) {
        throw when {
            scratch.usableSpace < MIN_FREE_BYTES -> BookException(BookException.Reason.NO_SPACE, e)
            // Shops and libraries use their own encryption, which no password opens.
            e.message.orEmpty().contains("security handler", ignoreCase = true) ->
                BookException(BookException.Reason.PROTECTED, e)
            else -> e
        }
    }

    private fun read(document: PDDocument, onProgress: (Float) -> Unit, ensureActive: () -> Unit): PdfBook {
        val lines = pageLines(document, onProgress, ensureActive)
        // A scanned book: only pictures of text, or a few words of the scanner.
        if (lines.sumOf { page -> page.sumOf { line -> line.text.count { it.isLetter() } } } < MIN_LETTERS) {
            throw BookException(BookException.Reason.NO_TEXT)
        }
        val body = PdfParagraphs.withoutRunningLines(lines)
        val chapters = PdfOutline.chapterRanges(outline(document), lines.size).mapNotNull { range ->
            ensureActive()
            val paragraphs = PdfParagraphs.paragraphs(body.subList(range.first - 1, range.last))
            // The heading that repeats the title is not read twice.
            val text = if (paragraphs.firstOrNull().equals(range.title, ignoreCase = true)) paragraphs.drop(1) else paragraphs
            if (text.isEmpty()) null else range to BookChapter(range.title, text)
        }
        onProgress(1f)
        val information = document.documentInformation
        val book = bookOf(
            information.title.orEmpty(),
            information.author.orEmpty(),
            document.documentCatalog.language.orEmpty(),
            chapters.map { it.second },
        )
        return PdfBook(book, chapters.map { it.first })
    }

    private fun pageLines(document: PDDocument, onProgress: (Float) -> Unit, ensureActive: () -> Unit): List<List<PdfLine>> {
        val count = document.numberOfPages
        val text = PdfPageText()
        var failure: Exception? = null
        var failed = 0
        val pages = document.pages.mapIndexed { index, page ->
            ensureActive()
            onProgress(index * 0.9f / count)
            fun skip(e: Exception): List<PdfLine> {
                AppLogger.w(TAG, "Page ${index + 1} cannot be read", e)
                failure = e
                failed++
                return emptyList()
            }
            try {
                text.lines(page)
            } catch (e: IOException) {
                skip(e)
            } catch (e: RuntimeException) {
                // PDFBox also throws these for a damaged font or picture on the page.
                skip(e)
            }
        }
        if (pages.isEmpty() || failed == pages.size) throw BookException(BookException.Reason.DAMAGED, failure)
        return pages
    }

    private fun outline(document: PDDocument): List<OutlineEntry> {
        val root = document.documentCatalog.documentOutline ?: return emptyList()
        val numbers = IdentityHashMap<COSDictionary, Int>()
        document.pages.forEachIndexed { index, page -> numbers.putIfAbsent(page.cosObject, index + 1) }
        // Damaged files can have bookmarks that lead back to themselves.
        var left = MAX_OUTLINE_ENTRIES
        fun entries(node: PDOutlineNode, depth: Int): List<OutlineEntry> = node.children().asSequence()
            .takeWhile { left-- > 0 }
            .map { item ->
                val children = if (depth < MAX_OUTLINE_DEPTH) entries(item, depth + 1) else emptyList()
                OutlineEntry(item.title.orEmpty(), pageNumber(document, item, numbers), children)
            }.toList()
        return entries(root, 1)
    }

    private fun pageNumber(document: PDDocument, item: PDOutlineItem, numbers: Map<COSDictionary, Int>): Int? = try {
        item.findDestinationPage(document)?.let { numbers[it.cosObject] }
    } catch (e: IOException) {
        AppLogger.w(TAG, "Bookmark without a usable page", e)
        null
    }
}
