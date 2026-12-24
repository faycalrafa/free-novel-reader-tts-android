package com.novelarrow.reader.data.importer

import com.novelarrow.reader.util.AppLogger
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** An empty [title] means the chapter is known by its number only. */
data class BookChapter(val title: String, val paragraphs: List<String>)

/** Empty strings mean the file did not say. */
data class Book(
    val title: String,
    val author: String,
    val language: String,
    val chapters: List<BookChapter>,
)

enum class BookFormat { PDF, EPUB, MOBI, FB2, DOCX, ODT, RTF, HTML, MARKDOWN, TEXT, ARCHIVE }

/** [isArchive] means a whole archive is refused, not one file in it. */
class BookException(val reason: Reason, cause: Throwable? = null, val isArchive: Boolean = false) : Exception(reason.name, cause) {
    enum class Reason { UNSUPPORTED, LOCKED, PROTECTED, NO_TEXT, DAMAGED, TOO_LARGE, NO_SPACE, NOT_READABLE }
}

private const val MAX_PLAIN_BYTES = 64L * 1024 * 1024

/** Runs a reader so that only [BookException] and cancellation can come out of it. */
internal fun readingBook(tag: String, source: File, block: () -> Book): Book {
    try {
        if (!source.isFile || !source.canRead()) throw BookException(BookException.Reason.NOT_READABLE)
        return block()
    } catch (e: BookException) {
        AppLogger.w(tag, "Book rejected: ${e.reason}", e)
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        AppLogger.e(tag, "Not enough memory to read the book", e)
        throw BookException(BookException.Reason.TOO_LARGE, e)
    } catch (e: StackOverflowError) {
        AppLogger.e(tag, "Book is nested too deeply", e)
        throw BookException(BookException.Reason.DAMAGED, e)
    } catch (e: IOException) {
        AppLogger.w(tag, "Failed to read the book", e)
        throw BookException(BookException.Reason.DAMAGED, e)
    } catch (e: RuntimeException) {
        AppLogger.w(tag, "Failed to parse the book", e)
        throw BookException(BookException.Reason.DAMAGED, e)
    }
}

internal fun readBounded(source: File): ByteArray {
    if (source.length() > MAX_PLAIN_BYTES) throw BookException(BookException.Reason.TOO_LARGE)
    return source.readBytes()
}

/** Drops chapters without text; a book with none left has nothing to read. */
internal fun bookOf(title: String, author: String, language: String, chapters: List<BookChapter>): Book {
    val kept = chapters.filter { chapter -> chapter.paragraphs.any { it.isNotBlank() } }
    if (kept.isEmpty()) throw BookException(BookException.Reason.NO_TEXT)
    return Book(title.trim(), author.trim(), language.trim(), kept)
}

private val spaces = Regex("[\\s\\u00A0]+")

internal fun cleanText(text: String): String = text.replace(spaces, " ").trim()
