package com.novelarrow.reader.data.importer

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.novelarrow.reader.data.browser.WebNovelDownloader
import com.novelarrow.reader.data.importer.BookException.Reason
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.parser.ChapterParser
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.ui.importer.bookUris
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BookImporterTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val shared get() = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NovelReader")
    private val internal get() = File(context.filesDir, "NovelReader")
    private lateinit var repository: LibraryRepository

    private val english = (1..12).joinToString("\n\n") { "Chapter $it\n\nThe miller counted sack $it.\n\nThen he slept." }

    @Before fun setUp() {
        clear()
        restart()
    }

    @After fun tearDown() {
        BookImports.cancel()
        clear()
        LibraryRepository.clearCacheForTesting()
    }

    private fun clear() {
        shared.deleteRecursively()
        internal.deleteRecursively()
    }

    private fun restart() {
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
    }

    private fun uri(name: String, bytes: ByteArray): Uri = Uri.parse("content://books/${Uri.encode(name)}").also {
        shadowOf(context.contentResolver).registerInputStreamSupplier(it) { bytes.inputStream() }
    }

    private fun import(name: String, bytes: ByteArray, maxBytes: Long = 1_000_000, onProgress: (Float) -> Unit = {}): Novel =
        runBlocking { BookImporter(context, maxBytes).import(uri(name, bytes), name, null, onProgress = onProgress).novels.single() }

    private fun titles(novel: Novel) = runBlocking { repository.getChapters(novel.id).map { it.title } }

    private fun assertNothingLeft() = runBlocking {
        assertEquals(emptyList<Novel>(), repository.getNovels(includeArchived = true))
        assertEquals(emptyList<File>(), (shared.walk() + internal.walk()).filter { it.isFile }.toList())
        assertEquals(emptyList<File>(), File(context.cacheDir, "book-import").listFiles().orEmpty().toList())
    }

    private fun assertFails(reason: Reason, block: () -> Unit) {
        try {
            block()
            fail("Expected $reason")
        } catch (e: BookException) {
            assertEquals(reason, e.reason)
        }
        assertNothingLeft()
    }

    @Test fun storesOneFilePerChapterInOrder() {
        val progress = mutableListOf<Float>()
        val novel = import("The Mill.txt", english.toByteArray(), onProgress = progress::add)
        assertEquals("The Mill", novel.title)
        assertEquals(12, novel.chapterCount)
        assertEquals((1..12).map { "${it.toString().padStart(4, '0')} - Chapter $it" }, titles(novel))
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())
        val file = File(shared, "The Mill/0002 - Chapter 2.html")
        assertEquals(file.readText(), File(internal, "The Mill/${file.name}").readText())
        val spoken = ChapterParser.parse(content = file.readText(), fileName = file.name).map { it.spokenText }
        assertEquals(listOf("The miller counted sack 2.", "Then he slept."), spoken)
    }

    @Test fun laterScansKeepTheNovelAndItsProgress() = runBlocking {
        val novel = import("The Mill.txt", english.toByteArray())
        val before = repository.getChapters(novel.id)
        repository.updateChapterProgress(novel.id, 4, 1, 3, isCompleted = false, chapterId = before[4].id)
        for (force in listOf(false, true)) {
            restart()
            repository.scanDownloadedWebNovels(forceFullRescan = force)
            repository.refreshEntireLibrary(forceFullRescan = force)
            val stored = repository.getNovels(includeArchived = true).single()
            val after = repository.getChapters(novel.id)
            assertEquals(novel.id to novel.title, stored.id to stored.title)
            assertEquals(before[4].id, stored.currentChapterId)
            assertEquals(before.map { Triple(it.id, it.title, it.orderIndex) }, after.map { Triple(it.id, it.title, it.orderIndex) })
            assertEquals(1, after[4].lastReadParagraphIndex)
        }
    }

    @Test fun arabicBookIsNamedAndWrittenRightToLeft() {
        val novel = import("كتاب.txt", List(3) { ARABIC }.joinToString("\n\n").toByteArray())
        assertEquals("كتاب", novel.title)
        assertEquals(listOf("0001 - الجزء 1"), titles(novel))
        val html = File(shared, "كتاب/0001 - الجزء 1.html").readText()
        assertTrue(html.contains("<html lang=\"ar\" dir=\"rtl\">"))
        assertTrue(html.contains("<h1>الجزء 1</h1>"))
        assertTrue(html.contains("<p>$ARABIC</p>"))
    }

    @Test fun pdfWithoutChaptersIsNamedByPages() {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/books/arabic-pages.pdf")).use { it.readBytes() }
        val names = titles(import("pages.pdf", bytes))
        assertTrue(names.toString(), names.first().matches(Regex("0001 - (الصفحات 1-\\d+|الصفحة 1)")))
    }

    @Test fun takenNamesGetANumber() {
        val text = "Some short text.".toByteArray()
        assertEquals("My_Book", import("My_Book.txt", text).title)
        assertEquals("my book (2)", import("my book.txt", text).title)
        assertEquals("My_Book (3)", import("My_Book.txt", text).title)
        assertEquals("Archive (2)", import("Archive.txt", text).title)
        assertEquals(4, runBlocking { repository.scanDownloadedWebNovels(forceFullRescan = true) }.size)
    }

    @Test fun rejectedFilesLeaveNothing() {
        assertFails(Reason.UNSUPPORTED) { import("photo.bin", ByteArray(100) { it.toByte() }) }
        assertFails(Reason.TOO_LARGE) { import("big.txt", ByteArray(2000) { 'a'.code.toByte() }, maxBytes = 1000) }
        assertFails(Reason.NO_TEXT) { import("empty.txt", ByteArray(0)) }
    }

    @Test fun ownFilesAndPathsAreRefused() {
        for (address in listOf("file:///data/secret.txt", "content://${context.packageName}.fileprovider/secret.txt",
            "content://0@${context.packageName}.fileprovider/secret.txt")) {
            assertFails(Reason.NOT_READABLE) {
                runBlocking { BookImporter(context).import(Uri.parse(address), "secret.txt", "text/plain") }
            }
        }
    }

    @Test fun failedWriteRemovesTheWrittenChapters() {
        internal.parentFile!!.mkdirs()
        internal.writeText("in the way")
        try {
            import("The Mill.txt", english.toByteArray())
            fail("Expected a failure")
        } catch (e: BookException) {
            assertEquals(Reason.NOT_READABLE, e.reason)
        }
        internal.delete()
        assertNothingLeft()
    }

    @Test fun cancelledWriteLeavesNothingEvenWithAScan() = runBlocking {
        val scanned = CopyOnWriteArrayList<Novel>()
        val job = async(Dispatchers.IO) {
            BookImporter(context).import(uri("The Mill.txt", english.toByteArray()), "The Mill.txt", null) {
                if (it > 0.8f) {
                    async(Dispatchers.IO) { scanned += repository.scanDownloadedWebNovels(forceFullRescan = true) }
                    Thread.sleep(100)
                    throw CancellationException("cancelled")
                }
            }
        }
        try {
            job.await()
            fail("Expected cancellation")
        } catch (e: CancellationException) {
            assertNotNull(e)
        }
        assertEquals(emptyList<Novel>(), scanned.toList())
        assertNothingLeft()
    }

    @Test fun sharedCopyIsLookedUpInTheExactFolder() {
        val provider = Robolectric.setupContentProvider(RecordingProvider::class.java, MediaStore.AUTHORITY)
        import("The.txt", "Some short text.".toByteArray())
        assertEquals(listOf("0001 - Part 1.html", "Download/NovelReader/The/"), provider.queries.single())
    }

    class RecordingProvider : ContentProvider() {
        val queries = CopyOnWriteArrayList<List<String>>()
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, sort: String?): Cursor? {
            if (where?.contains(MediaStore.Downloads.RELATIVE_PATH) == true) queries += args.orEmpty().toList()
            return null
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    @Test fun queueShowsFailuresThenTheFirstBook() = runBlocking {
        BookImports.start(context, listOf(
            uri("First.txt", "Some short text.".toByteArray()),
            uri("photo.bin", ByteArray(100) { it.toByte() }),
            Uri.parse("file:///secret.txt"),
            uri("Second.txt", "Another short text.".toByteArray()),
        ))
        fun failure(state: ImportState) = (state as ImportState.Failed).let { it.reason to it.name }
        withTimeout(20_000) { BookImports.state.first { it !is ImportState.Working } }
        assertEquals(Reason.UNSUPPORTED to "photo.bin", failure(BookImports.state.value))
        BookImports.dismiss()
        assertEquals(Reason.NOT_READABLE to "secret.txt", failure(BookImports.state.value))
        BookImports.dismiss()
        assertEquals(ImportState.Done("web_novel_First", 1), BookImports.state.value)
        BookImports.dismiss()
        assertEquals(ImportState.Idle, BookImports.state.value)
        assertEquals(setOf("First", "Second"), repository.getNovels().map { it.title }.toSet())
    }

    @Test fun cancelStopsTheQueue() = runBlocking {
        val files = (1..20).map { uri("Book $it.txt", english.toByteArray()) }
        BookImports.start(context, files)
        BookImports.cancel()
        assertEquals(ImportState.Idle, BookImports.state.value)
        delay(300)
        assertEquals(ImportState.Idle, BookImports.state.value)
        assertNothingLeft()
    }

    @Test fun onlyFilesInAnIntentAreBooks() {
        val book = Uri.parse("content://books/a.pdf")
        assertEquals(listOf(book), bookUris(Intent(Intent.ACTION_VIEW, book)))
        assertEquals(listOf(book), bookUris(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, book)))
        assertEquals(
            listOf(book, book),
            bookUris(Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(book, book))),
        )
        assertTrue(bookUris(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "https://example.com")).isEmpty())
        assertTrue(bookUris(Intent(Intent.ACTION_MAIN)).isEmpty())
    }

    @Test fun titleComesFromTheBookOnlyWhenItMeansSomething() {
        assertEquals("The Old Mill", BookNames.novelTitle(" The Old Mill ", "x.pdf"))
        for (junk in listOf("", "Untitled", "untitled-1", "Microsoft Word - draft", "/home/me/book", "C:\\books\\a", "a.docx", "***")) {
            assertEquals(junk, "My file", BookNames.novelTitle(junk, "My file.fb2.zip"))
        }
        assertEquals("hidden", BookNames.novelTitle("..hidden..", "x.pdf"))
        assertEquals("Vol. 2", BookNames.novelTitle("", "Vol. 2.epub"))
        assertEquals("Book", BookNames.novelTitle("", ""))
        assertEquals(80, BookNames.novelTitle("a".repeat(200), "x").length)
        val emoji = BookNames.novelTitle("a".repeat(79) + "\uD83D\uDE00", "x")
        assertFalse(emoji.last().isSurrogate())
        assertEquals("0003 - A_B.html", BookNames.chapterFile(2, "A/B", "Part 3"))
        assertEquals("0003 - Page 7.html", BookNames.chapterFile(2, "", BookNames.chapterLabel(2, PageRange("", 7, 7), false)))
    }

    @Test fun otherLanguagesAreWrittenAsBefore() {
        val before = "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"utf-8\">\n" +
            "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
            "  <title>Mill &amp; Co - Chapter 3</title>\n  <style>\n" +
            "    body { font-family: system-ui, -apple-system, sans-serif; line-height: 1.6; padding: 16px; max-width: 800px; margin: 0 auto; }\n" +
            "    h1 { font-size: 1.4em; margin-bottom: 0.8em; }\n    p { margin-bottom: 1em; text-indent: 1.5em; }\n" +
            "  </style>\n</head>\n<body>\n  <h1>Mill &amp; Co Chapter 3</h1>\n  <div id=\"chapter-content\">\n" +
            "    <p>He said &quot;كتاب&quot; twice.</p>\n  </div>\n</body>\n</html>\n"
        fun html(text: String, language: String?) =
            WebNovelDownloader.generateCleanChapterHtml("Mill & Co", "", 3, listOf(" $text ", ""), language = language)
        assertEquals(before, html("He said \"كتاب\" twice.", null))
        assertEquals(before, html("He said \"كتاب\" twice.", "en"))
        assertTrue(html("Text", "ar-EG").contains("<html lang=\"ar\" dir=\"rtl\">"))
        assertTrue(html(ARABIC, null).contains("<html lang=\"ar\" dir=\"rtl\">"))
        assertTrue(html(ARABIC, "fa").contains("<html lang=\"en\">"))
    }
}
