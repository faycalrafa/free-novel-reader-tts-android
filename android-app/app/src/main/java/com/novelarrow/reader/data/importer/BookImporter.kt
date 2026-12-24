package com.novelarrow.reader.data.importer

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.novelarrow.reader.data.backup.BackupRestoreManager
import com.novelarrow.reader.data.browser.WebNovelDownloader
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.NovelDeduplicator
import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.Normalizer
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** [novels] in the order of the archive, or the only one. [failures] are files in an archive that could not be read. */
class ImportResult(val novels: List<Novel>, val failures: List<ImportFailure>)

data class ImportFailure(val reason: BookException.Reason, val name: String, val isArchive: Boolean)

/**
 * Turns a book file into a novel stored like a downloaded one, and an archive into several.
 * Throws only [BookException] and cancellation.
 */
class BookImporter internal constructor(context: Context, private val maxBytes: Long, private val limits: ArchiveLimits) {

    constructor(context: Context, maxBytes: Long = MAX_BYTES) : this(context, maxBytes, ArchiveLimits())

    private val context = context.applicationContext
    private val repository = LibraryRepository(this.context)

    private class ChapterFile(val name: String, val html: String)

    /**
     * [stream] is the content of [uri] when the caller had to open it early; it is closed here.
     * [onNovel] gets the name of each novel in an archive, its number from 1, and how many there are.
     */
    suspend fun import(
        uri: Uri,
        name: String?,
        mime: String?,
        stream: InputStream? = null,
        onNovel: (String, Int, Int) -> Unit = { _, _, _ -> },
        onProgress: (Float) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        val fileName = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        val copied = { part: Float -> onProgress(COPIED + (1f - COPIED) * part) }
        withTemporaryFile { copy ->
            copy(stream ?: openBook(context, uri), copy, fileName, mime)
            onProgress(COPIED)
            val format = detect(copy, fileName, mime)
            if (format == BookFormat.ARCHIVE) importArchive(copy, fileName, onNovel, copied)
            else ImportResult(listOf(importBook(copy, fileName, format, copied)), emptyList())
        }
    }

    private suspend fun <T> withTemporaryFile(block: suspend (File) -> T): T {
        val file = File(cacheDirectory(context), UUID.randomUUID().toString())
        try {
            return block(file)
        } finally {
            delete(file)
        }
    }

    private fun delete(file: File) {
        if (file.exists() && !file.delete()) AppLogger.w(TAG, "A temporary book copy was not deleted")
    }

    /** Deletes [source] as soon as it is read. */
    private suspend fun importBook(source: File, fileName: String, format: BookFormat?, onProgress: (Float) -> Unit): Novel {
        val read = read(source, format) { onProgress(READ * it) }
        delete(source)
        currentCoroutineContext().ensureActive()
        val chapters = read.book.chapters
        val isArabic = WebNovelDownloader.isMostlyArabic(chapters.asSequence().flatMap { it.paragraphs }.asIterable())
        val wanted = BookNames.novelTitle(read.book.title, fileName)
        val novel = store(wanted, chapters.size, { onProgress(READ + (1f - READ) * it) }) { title, index ->
            val chapter = chapters[index]
            val label = BookNames.chapterLabel(index, read.pages.getOrNull(index), isArabic)
            val html = WebNovelDownloader.generateCleanChapterHtml(
                novelTitle = title,
                chapterTitle = chapter.title.ifBlank { label },
                chapterNumber = index + 1,
                paragraphs = chapter.paragraphs,
                language = if (isArabic) "ar" else null,
            )
            ChapterFile(BookNames.chapterFile(index, chapter.title, label), html)
        }
        return novel ?: throw BookException(BookException.Reason.NO_TEXT)
    }

    private suspend fun importArchive(
        source: File,
        fileName: String,
        onNovel: (String, Int, Int) -> Unit,
        onProgress: (Float) -> Unit,
    ): ImportResult {
        val coroutine = currentCoroutineContext()
        val active = { coroutine.ensureActive() }
        if (!BookFormats.isGzip(head(source))) return importNovels(source, fileName, fileName, onNovel, onProgress)
        return withTemporaryFile { unpacked ->
            val name = ArchiveReader.gunzip(source, fileName, unpacked, limits, active)
            delete(source)
            val format = detect(unpacked, name, null)
            when {
                format != BookFormat.ARCHIVE -> ImportResult(listOf(importBook(unpacked, name, format, onProgress)), emptyList())
                BookFormats.isTar(head(unpacked)) -> importNovels(unpacked, fileName, name, onNovel, onProgress)
                else -> throw BookException(BookException.Reason.UNSUPPORTED)
            }
        }
    }

    /** A bad file does not stop the others, but a limit of the whole archive or a full storage does. */
    private suspend fun importNovels(
        source: File,
        fileName: String,
        archiveName: String,
        onNovel: (String, Int, Int) -> Unit,
        onProgress: (Float) -> Unit,
    ): ImportResult {
        val coroutine = currentCoroutineContext()
        val novels = mutableListOf<Novel>()
        val failures = mutableListOf<ImportFailure>()
        ArchiveReader(source, limits) { coroutine.ensureActive() }.use { archive ->
            val found = archive.novels(BookNames.archiveTitle(archiveName))
            for ((index, item) in found.withIndex()) {
                coroutine.ensureActive()
                onNovel(BookNames.novelTitle("", item.name), index + 1, found.size)
                val progress = { part: Float -> onProgress((index + part) / found.size) }
                try {
                    val novel = if (item.entries.size > 1) importFolder(archive, item, failures, progress)
                    else withTemporaryFile { file ->
                        archive.extract(item.entries[0], file)
                        importBook(file, item.name, detect(file, item.name, null), progress)
                    }
                    if (novel != null) novels += novel
                } catch (e: BookException) {
                    AppLogger.w(TAG, "A novel of the archive was not added: ${e.reason}", e)
                    failures += ImportFailure(e.reason, if (e.isArchive) fileName else item.name, e.isArchive)
                    if (e.stopsArchive()) break
                } catch (e: OutOfMemoryError) {
                    AppLogger.e(TAG, "Not enough memory for a novel of the archive", e)
                    failures += ImportFailure(BookException.Reason.TOO_LARGE, item.name, isArchive = false)
                }
                onProgress((index + 1f) / found.size)
            }
        }
        // One message for each reason: an archive can have hundreds of bad files.
        val messages = failures.groupBy { it.reason to it.isArchive }.values
            .map { same -> same[0].copy(name = same.take(MAX_NAMES).map { it.name }.distinct().joinToString(", ")) }
        return ImportResult(novels, messages)
    }

    private fun BookException.stopsArchive() = isArchive || reason == BookException.Reason.NO_SPACE

    /** Null when no chapter could be read; [failures] tells why. */
    private suspend fun importFolder(
        archive: ArchiveReader,
        item: ArchiveNovel,
        failures: MutableList<ImportFailure>,
        onProgress: (Float) -> Unit,
    ): Novel? {
        val names = BookNames.archiveChapterFiles(item.entries.map { it.name })
        return store(BookNames.novelTitle("", item.name), names.size, onProgress) { title, index ->
            val entry = item.entries[index]
            try {
                withTemporaryFile { file ->
                    archive.extract(entry, file)
                    ChapterFile(names[index], chapterHtml(file, entry.name, title, index))
                }
            } catch (e: BookException) {
                if (e.stopsArchive()) throw e
                AppLogger.w(TAG, "A chapter of the archive was not added: ${e.reason}", e)
                failures += ImportFailure(e.reason, entry.name, isArchive = false)
                null
            } catch (e: OutOfMemoryError) {
                AppLogger.e(TAG, "Not enough memory for a chapter of the archive", e)
                failures += ImportFailure(BookException.Reason.TOO_LARGE, entry.name, isArchive = false)
                null
            }
        }
    }

    /** HTML stays as it is, because it may be a page that the app itself saved. */
    private fun chapterHtml(file: File, name: String, novelTitle: String, index: Int): String {
        val format = BookFormats.byName(name)
        if (format == BookFormat.HTML) {
            val bytes = readBounded(file)
            val html = TextDecoding.decode(bytes)
            if (html.isBlank()) throw BookException(BookException.Reason.NO_TEXT)
            // It is stored in UTF-8, so another character set in its head would be wrong.
            return if (html.toByteArray().contentEquals(bytes)) html else html.replaceFirst(declaredCharset, "$1utf-8")
        }
        val book = TextBookReader.read(file, markdown = format == BookFormat.MARKDOWN)
        val first = book.chapters.first().title
        val title = book.title.ifBlank { first }
        val paragraphs = book.chapters.flatMapIndexed { at, chapter ->
            val isShown = chapter.title.isBlank() || (at == 0 && chapter.title == title)
            if (isShown) chapter.paragraphs else listOf(chapter.title) + chapter.paragraphs
        }
        return WebNovelDownloader.generateCleanChapterHtml(
            novelTitle, title.ifBlank { name.substringBeforeLast('.') }, index + 1, paragraphs,
        )
    }

    private suspend fun copy(input: InputStream, target: File, name: String, mime: String?) {
        val coroutine = currentCoroutineContext()
        try {
            input.use {
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    var limit = maxBytes
                    while (true) {
                        coroutine.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > limit) {
                            // Only an archive may be larger than a book.
                            val isArchive = detect(target, name, mime) == BookFormat.ARCHIVE
                            limit = if (isArchive) limits.totalBytes else maxBytes
                            if (total > limit) throw BookException(BookException.Reason.TOO_LARGE, isArchive = isArchive)
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
        } catch (e: IOException) {
            throw storageFailure(target.parentFile, e)
        } catch (e: SecurityException) {
            throw BookException(BookException.Reason.NOT_READABLE, e)
        }
    }

    private fun head(source: File): ByteArray = source.inputStream().use { input ->
        val bytes = ByteArray(minOf(source.length(), HEAD_BYTES).toInt())
        var size = 0
        while (size < bytes.size) {
            val count = input.read(bytes, size, bytes.size - size)
            if (count < 0) break
            size += count
        }
        bytes.copyOf(size)
    }

    private fun detect(source: File, name: String, mime: String?): BookFormat? {
        val head = head(source)
        val format = BookFormats.detect(name, mime, head)
        // A zip with an FB2 book can have more books.
        val isMaybeMore = format == BookFormat.FB2 && BookFormats.isZip(head) && !name.endsWith(".fb2.zip", ignoreCase = true)
        return if (isMaybeMore) BookFormat.ARCHIVE else format
    }

    private suspend fun read(source: File, format: BookFormat?, onProgress: (Float) -> Unit): PdfBook {
        val coroutine = currentCoroutineContext()
        val active = { coroutine.ensureActive() }
        val book = when (format) {
            BookFormat.PDF -> return PdfReader.read(context, source, onProgress, active)
            BookFormat.EPUB -> EpubReader.read(source, onProgress, active)
            BookFormat.MOBI -> MobiReader.read(source, onProgress, active)
            BookFormat.FB2 -> Fb2Reader.read(source, onProgress, active)
            BookFormat.DOCX -> DocxReader.read(source, onProgress, active)
            BookFormat.ODT -> OdtReader.read(source, onProgress, active)
            BookFormat.RTF -> RtfReader.read(source, onProgress, active)
            BookFormat.HTML -> HtmlBookReader.read(source, onProgress, active)
            BookFormat.MARKDOWN -> TextBookReader.read(source, onProgress, active, markdown = true)
            BookFormat.TEXT -> TextBookReader.read(source, onProgress, active, markdown = false)
            // An archive inside an archive is not opened.
            BookFormat.ARCHIVE, null -> throw BookException(BookException.Reason.UNSUPPORTED)
        }
        return PdfBook(book, emptyList())
    }

    /** Asks [chapter] for each file and leaves out those that are null. Null when there was none, and nothing is left behind. */
    private suspend fun store(
        wanted: String,
        count: Int,
        onProgress: (Float) -> Unit,
        chapter: suspend (title: String, index: Int) -> ChapterFile?,
    ): Novel? = repository.withoutScans {
        val title = freeTitle(wanted)
        var written = 0
        try {
            for (index in 0 until count) {
                currentCoroutineContext().ensureActive()
                chapter(title, index)?.let {
                    write(title, it.name, it.html)
                    written++
                }
                onProgress((index + 1f) / count)
            }
            if (written == 0) {
                discard(title)
                return@withoutScans null
            }
            val novel = withContext(NonCancellable) { repository.addImportedBook(title) }
                ?: throw BookException(BookException.Reason.NOT_READABLE)
            currentCoroutineContext().ensureActive()
            novel
        } catch (e: Throwable) {
            withContext(NonCancellable) { discard(title) }
            if (e !is Exception || e is BookException || e is CancellationException) throw e
            AppLogger.e(TAG, "Failed to store the book", e)
            throw storageFailure(context.filesDir, e)
        }
    }

    /** The writer only logs its failures, so the copies that library scans rely on are checked here. */
    private fun write(title: String, fileName: String, html: String) {
        val size = html.toByteArray().size.toLong()
        val saved = WebNovelDownloader.saveChapterFile(context, title, fileName, html)
        for (file in listOf(saved, File(internalRoot(), "$title/$fileName"))) {
            if (file.length() != size) throw storageFailure(file.parentFile, IOException("Incomplete chapter file"))
        }
    }

    private fun storageFailure(directory: File?, cause: Exception): BookException {
        val isFull = directory != null && directory.exists() && directory.usableSpace < MIN_FREE_BYTES
        AppLogger.w(TAG, "Book not stored, storage full: $isFull", cause)
        return BookException(if (isFull) BookException.Reason.NO_SPACE else BookException.Reason.NOT_READABLE, cause)
    }

    /** Scans join folders whose names differ only in case, spaces, "_" or "-", so such names count as taken. */
    private suspend fun freeTitle(wanted: String): String {
        val taken = mutableSetOf(ARCHIVE_FOLDER)
        for (novel in repository.getNovels(includeArchived = true)) {
            taken += LibraryRepository.normalizeForMatching(novel.title)
            taken += LibraryRepository.normalizeForMatching(novel.id.removePrefix(NOVEL_ID_PREFIX))
        }
        for (root in BackupRestoreManager.getNovelReaderRoots(context) + internalRoot()) {
            root.list()?.mapTo(taken) { LibraryRepository.normalizeForMatching(it) }
        }
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) wanted else "$wanted ($it)" }
            .first { LibraryRepository.normalizeForMatching(it) !in taken }
    }

    /** Removes everything of an unfinished import. [title] was free before, so all of it is ours. */
    private suspend fun discard(title: String) {
        try {
            repository.getNovels(includeArchived = true).filter { it.id == NOVEL_ID_PREFIX + title }
                .forEach { repository.deleteNovel(it.id, deleteFilesFromDisk = true) }
            WebNovelDownloader.getNovelDownloadDirectory(context, title).deleteRecursively()
            File(internalRoot(), title).deleteRecursively()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${MediaStore.Downloads.RELATIVE_PATH} = ?",
                    arrayOf("${Environment.DIRECTORY_DOWNLOADS}/NovelReader/$title/"),
                )
                val shared = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val folder = File(shared, "NovelReader/$title")
                if (folder.exists() && !folder.delete()) AppLogger.w(TAG, "The shared folder of the import is not empty")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to remove an unfinished import", e)
        }
    }

    private fun internalRoot() = File(context.filesDir, "NovelReader")

    companion object {
        private const val TAG = "BookImporter"
        private const val MAX_BYTES = 500L * 1024 * 1024
        private const val HEAD_BYTES = 256L * 1024
        private const val MIN_FREE_BYTES = 2L * 1024 * 1024
        private const val COPIED = 0.1f
        private const val READ = 0.55f
        private const val MAX_NAMES = 20
        private val declaredCharset = Regex("(?i)(<meta[^>]*charset\\s*=\\s*[\"']?)[a-z0-9._:-]+")
        private const val ARCHIVE_FOLDER = "archive"
        private const val NOVEL_ID_PREFIX = "web_novel_"

        private fun cacheDirectory(context: Context) = File(context.cacheDir, "book-import").apply { mkdirs() }

        /** Deletes copies left behind when the app was closed during an import. */
        internal fun clearCache(context: Context) {
            if (!cacheDirectory(context).deleteRecursively()) AppLogger.w(TAG, "Old book copies were not deleted")
        }

        /**
         * Other apps choose the address they send. Only content of other apps is opened, because a path or
         * an address of this app would copy private files into the shared library.
         */
        internal fun openBook(context: Context, uri: Uri): InputStream {
            val authority = uri.authority.orEmpty().substringAfterLast('@')
            if (uri.scheme != ContentResolver.SCHEME_CONTENT || authority.startsWith(context.packageName)) {
                AppLogger.w(TAG, "Refused a book address with scheme ${uri.scheme}")
                throw BookException(BookException.Reason.NOT_READABLE)
            }
            return try {
                context.contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to open the book", e)
                throw BookException(BookException.Reason.NOT_READABLE, e)
            } ?: throw BookException(BookException.Reason.NOT_READABLE)
        }
    }
}

/** Names of the novel and its chapter files. */
internal object BookNames {

    private const val MAX_CHARS = 80
    private val hidden = Regex("[\\p{Cc}\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    private val bookExtension =
        Regex("(?i)(\\.fb2\\.zip|\\.(pdf|epub|mobi|azw3?|prc|fb2|docx?|odt|rtf|x?html?|md|markdown|txt|text|indd|qxd))$")
    private const val MAX_FILE_BYTES = 200
    private val archiveExtension = Regex("(?i)(\\.tar)?\\.(zip|gz|tgz|tar)$")
    private val path = Regex("(?i)^(file:|https?:|/|\\\\|[a-z]:[\\\\/]).*")
    private val placeholder =
        Regex("(?i)^(untitled|unknown|no title|title|بدون عنوان|بلا عنوان)[\\s\\d_.-]*$|^microsoft (word|powerpoint) - .*")

    fun novelTitle(metadata: String, fileName: String): String {
        val title = metadata.trim()
        val isMeaningful = !placeholder.matches(title) && !path.matches(title) && !bookExtension.containsMatchIn(title)
        return (if (isMeaningful) safe(title) else null) ?: safe(fileName.trim().replace(bookExtension, "")) ?: "Book"
    }

    fun chapterLabel(index: Int, pages: PageRange?, isArabic: Boolean): String = when {
        pages == null -> if (isArabic) "الجزء ${index + 1}" else "Part ${index + 1}"
        pages.first == pages.last -> if (isArabic) "الصفحة ${pages.first}" else "Page ${pages.first}"
        else -> "${if (isArabic) "الصفحات" else "Pages"} ${pages.first}-${pages.last}"
    }

    fun chapterFile(index: Int, title: String, label: String): String =
        "${number(index)} - ${safe(title.replace(":", " -")) ?: label}.html"

    /** BookReader names its own exports "<title>_archive.zip"; the title comes back without that. */
    fun archiveTitle(fileName: String): String = fileName.trim().replace(archiveExtension, "").removeSuffix("_archive")

    /**
     * Names for the chapter files of an archive folder, given in reading order. They keep their names, unless the library
     * would order them in another way or take two of them for one chapter: then all get a number, which it does not show.
     */
    fun archiveChapterFiles(names: List<String>): List<String> {
        val files = names.map { name ->
            val extension = name.substringAfterLast('.', "").lowercase().takeIf { it == "htm" } ?: "html"
            var base = WebNovelDownloader.sanitizeFileName(name.substringBeforeLast('.').replace(hidden, "")).trim('.', ' ')
            while (base.toByteArray().size > MAX_FILE_BYTES) base = base.dropLast(if (base.last().isLowSurrogate()) 2 else 1)
            base.trimEnd('.', ' ').ifEmpty { "_" } to extension
        }
        val isDistinct = files.map { NovelDeduplicator.generateCanonicalChapterId("", "${it.first}.html") }.toSet().size == files.size
        val isOrdered = files.zipWithNext().all { (a, b) ->
            NaturalOrderComparator.compare(a.first, b.first) < 0 &&
                NaturalOrderComparator.compare("${a.first}.${a.second}", "${b.first}.${b.second}") < 0
        }
        return files.mapIndexed { index, (base, extension) ->
            if (isDistinct && isOrdered) "$base.$extension" else "${number(index)} - $base.$extension"
        }
    }

    private fun number(index: Int) = (index + 1).toString().padStart(4, '0')

    /** Null when nothing readable is left. Leading dots would hide the file from scans; Android drops trailing ones. */
    private fun safe(text: String): String? {
        val clean = Normalizer.normalize(text, Normalizer.Form.NFC).replace(Regex("\\s+"), " ").replace(hidden, "")
        if (clean.none { it.isLetterOrDigit() || it.isSurrogate() }) return null
        val name = WebNovelDownloader.sanitizeFileName(clean).trimStart('.', ' ')
        val end = if (name.length > MAX_CHARS && name[MAX_CHARS - 1].isHighSurrogate()) MAX_CHARS - 1 else MAX_CHARS
        return name.take(end).trimEnd('.', ' ')
    }
}
