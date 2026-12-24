package com.novelarrow.reader.data.importer

import android.net.Uri
import android.os.Environment
import com.novelarrow.reader.data.export.FileFusionManager
import com.novelarrow.reader.data.importer.BookException.Reason
import com.novelarrow.reader.data.parser.ChapterParser
import com.novelarrow.reader.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.zip.CRC32
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val context get() = RuntimeEnvironment.getApplication()
    private val shared get() = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NovelReader")
    private val internal get() = File(context.filesDir, "NovelReader")
    private lateinit var repository: LibraryRepository

    @Before fun setUp() {
        clear()
        repository = LibraryRepository(context)
    }

    @After fun tearDown() {
        BookImports.cancel()
        clear()
    }

    private fun clear() {
        shared.deleteRecursively()
        internal.deleteRecursively()
        LibraryRepository.clearCacheForTesting()
    }

    private fun page(text: String) = "<html><head><title>x</title></head><body><p>$text</p></body></html>"

    private fun fb2(title: String) = "<FictionBook><description><title-info><book-title>$title</book-title></title-info></description>" +
        "<body><section><title><p>One</p></title><p>Text of $title.</p></section></body></FictionBook>"

    private fun zipped(vararg entries: Pair<String, String>, charset: Charset = Charsets.UTF_8): ByteArray =
        ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes, charset).use { out ->
                for ((path, content) in entries) {
                    out.putNextEntry(ZipEntry(path))
                    out.write(content.toByteArray())
                    out.closeEntry()
                }
            }
        }.toByteArray()

    private fun tarred(vararg entries: Pair<String, String>): ByteArray = ByteArrayOutputStream().also { out ->
        fun block(name: ByteArray, type: Char, content: ByteArray) {
            val header = ByteArray(512)
            name.copyInto(header, 0, 0, minOf(name.size, 100))
            "%011o".format(content.size).toByteArray().copyInto(header, 124)
            header[156] = type.code.toByte()
            "ustar\u000000".toByteArray().copyInto(header, 257)
            "        ".toByteArray().copyInto(header, 148)
            "%06o\u0000 ".format(header.sumOf { it.toInt() and 0xFF }).toByteArray().copyInto(header, 148)
            out.write(header)
            out.write(content)
            out.write(ByteArray((512 - content.size % 512) % 512))
        }
        for ((path, content) in entries) {
            val name = path.toByteArray()
            if (name.size > 100) block("long".toByteArray(), 'L', name + 0)
            block(name, if (path.endsWith("/")) '5' else '0', content.toByteArray())
        }
        out.write(ByteArray(1024))
    }.toByteArray()

    private fun gzipped(bytes: ByteArray, name: String? = null): ByteArray {
        val plain = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()
        if (name == null) return plain
        val header = plain.copyOf(10).also { it[3] = 8 }
        return header + name.toByteArray() + 0 + plain.copyOfRange(10, plain.size)
    }

    private fun uri(name: String, bytes: ByteArray): Uri = Uri.parse("content://books/${Uri.encode(name)}").also {
        shadowOf(context.contentResolver).registerInputStreamSupplier(it) { bytes.inputStream() }
    }

    private fun import(
        name: String,
        bytes: ByteArray,
        limits: ArchiveLimits = ArchiveLimits(reservedBytes = 0),
        onNovel: (String, Int, Int) -> Unit = { _, _, _ -> },
    ): ImportResult = runBlocking {
        BookImporter(context, 1_000_000, limits).import(uri(name, bytes), name, null, onNovel = onNovel)
    }

    private fun chapters(title: String) = runBlocking {
        val novel = repository.getNovels().single { it.title == title }
        repository.getChapters(novel.id).map { it.title }
    }

    private fun titles(result: ImportResult) = result.novels.map { it.title }

    private fun assertRefused(reason: Reason, block: () -> Unit) {
        val error = assertThrows(BookException::class.java) { block() }
        assertEquals(reason to true, error.reason to error.isArchive)
        assertNoFiles()
    }

    private fun assertNoFiles() {
        assertEquals(emptyList<File>(), (shared.walk() + internal.walk()).filter { it.isFile }.toList())
        assertEquals(emptyList<File>(), File(context.cacheDir, "book-import").listFiles().orEmpty().toList())
    }

    @Test fun booksAndChapterFoldersBecomeNovels() {
        val shown = mutableListOf<String>()
        val result = import("Shelf.zip", zipped(
            "All/River/Chapter 10.html" to page("Ten."), "All/River/Chapter 2.html" to page("Two."),
            "All/Hill/1.txt" to "Start\n\nOf the hill.", "All/Hill/2.md" to "# Peak\n\nThe **top**.",
            "b.fb2" to fb2("Second Book"), "a.fb2" to fb2("First Book"),
            "__MACOSX/a.fb2" to "x", "All/River/.hidden.html" to "x", "cover.jpg" to "x", "inner.zip" to "x",
        ), onNovel = { name, novel, novels -> shown += "$name $novel/$novels" })
        assertEquals(listOf("First Book", "Hill", "River", "Second Book").sorted(), titles(result).sorted())
        assertEquals(emptyList<ImportFailure>(), result.failures)
        assertEquals(listOf("a 1/4", "Hill 2/4", "River 3/4", "b 4/4"), shown)
        assertEquals(listOf("Chapter 2", "Chapter 10"), chapters("River"))
        assertEquals(page("Two."), File(shared, "River/Chapter 2.html").readText())
        assertEquals(listOf("1", "2"), chapters("Hill"))
        val html = File(shared, "Hill/2.html").readText()
        assertTrue(html, html.contains("<h1>Peak</h1>") && html.contains("<p>The top.</p>") && html.contains("id=\"chapter-content\""))
        assertEquals(emptyList<File>(), File(context.cacheDir, "book-import").listFiles().orEmpty().toList())
    }

    @Test fun storedBooksInsideAZipDoNotHideIt() {
        val epub = zip(temp.root, "x.epub", "mimetype" to "application/epub+zip", "META-INF/container.xml" to "x").readBytes()
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("a.epub").apply {
                    method = ZipEntry.STORED
                    size = epub.size.toLong()
                    crc = CRC32().apply { update(epub) }.value
                })
                zip.write(epub)
                zip.closeEntry()
            }
        }.toByteArray()
        assertEquals(BookFormat.ARCHIVE, BookFormats.detect("a.zip", null, bytes))
        assertEquals(BookFormat.EPUB, BookFormats.detect("a.zip", null, epub))
    }

    @Test fun tarGzHasChaptersAtTheTopAndLongNames() {
        val long = "n".repeat(120)
        val bytes = gzipped(tarred("./" to "", "./2.html" to page("Two."), "./1.html" to page("One."),
            "$long/1.html" to page("A."), "$long/2.html" to page("B.")))
        assertEquals(setOf("Tale", "n".repeat(80)), titles(import("Tale.tar.gz", bytes)).toSet())
        assertEquals(listOf("1", "2"), chapters("Tale"))
        assertEquals(listOf("Tale (2)"), titles(import("Tale.tgz", gzipped(tarred("1.html" to page("x"), "2.html" to page("y"))))))
    }

    @Test fun gzOfOneFileIsThatFile() {
        val text = "Some short text.".toByteArray()
        assertEquals(listOf("Story"), titles(import("Story.txt.gz", gzipped(text))))
        assertEquals(listOf("رواية"), titles(import("download.gz", gzipped(text, "رواية.txt"))))
        val error = assertThrows(BookException::class.java) { import("a.zip.gz", gzipped(zipped("a.txt" to "x"))) }
        assertEquals(Reason.UNSUPPORTED, error.reason)
    }

    @Test fun oldArabicAndLatinNamesAreReadable() {
        val arabic = zipped("رواية/فصل 1.html" to page("x"), "رواية/فصل 2.html" to page("y"), charset = Charset.forName("windows-1256"))
        assertEquals(listOf("رواية"), titles(import("a.zip", arabic)))
        assertEquals(listOf("فصل 1", "فصل 2"), chapters("رواية"))
        assertEquals("Müller", ArchiveNames.decode("Müller".toByteArray(Charset.forName("IBM437"))))
        assertEquals("فصل", ArchiveNames.decode("فصل".toByteArray()))
    }

    @Test fun pathsCannotLeaveTheNovel() {
        val result = import("Trip.zip", zipped("../../x.html" to page("x"), "/y.html" to page("y"), "..\\..\\z.html" to page("z")))
        assertEquals(listOf("Trip"), titles(result))
        assertEquals(listOf("x", "y", "z"), chapters("Trip"))
        assertTrue((shared.walk() + internal.walk()).filter { it.isFile }.all { it.parentFile!!.name == "Trip" })
        assertNull(ArchiveNames.path("../.."))
        assertNull(ArchiveNames.path("a/.git/b.html"))
    }

    @Test fun lockedEntriesAreNamed() {
        fun lock(bytes: ByteArray, name: String) = bytes.also {
            val text = String(it, Charsets.ISO_8859_1)
            val directory = text.indexOf("PK\u0001\u0002")
            val at = text.indexOf(name, directory) - 46
            it[at + 8] = (it[at + 8].toInt() or 1).toByte()
        }
        assertRefused(Reason.LOCKED) { import("a.zip", lock(zipped("a.txt" to "text"), "a.txt")) }
        val result = import("b.zip", lock(zipped("a.txt" to "text", "b.fb2" to fb2("Open")), "a.txt"))
        assertEquals(listOf("Open"), titles(result))
        assertEquals(listOf(ImportFailure(Reason.LOCKED, "a.txt", false)), result.failures)
    }

    @Test fun limitsStopTheImport() {
        val bytes = zipped("a.txt" to "a".repeat(600), "b.txt" to "b".repeat(600))
        val limits = ArchiveLimits(reservedBytes = 0)
        assertRefused(Reason.TOO_LARGE) { import("a.zip", bytes, limits.copy(entries = 1)) }
        assertRefused(Reason.TOO_LARGE) { import("a.zip", bytes, limits.copy(totalBytes = 1000)) }
        assertRefused(Reason.TOO_LARGE) { import("a.zip", bytes, limits.copy(reservedBytes = Long.MAX_VALUE / 2)) }
        assertRefused(Reason.TOO_LARGE) { import("a.txt.gz", gzipped("a".repeat(600).toByteArray()), limits.copy(entryBytes = 500)) }
        assertRefused(Reason.TOO_LARGE) { import("a.tar.gz", gzipped(tarred("a.txt" to "a".repeat(9000))), limits.copy(totalBytes = 5000)) }
        val small = import("c.zip", zipped("a.txt" to "a".repeat(600), "b.txt" to "b".repeat(600), "c/x.fb2" to fb2("Small")), limits.copy(entryBytes = 500))
        assertEquals(listOf("Small"), titles(small))
        assertEquals(Reason.TOO_LARGE, small.failures.single().reason)
    }

    /** The size in the directory may be a lie, so the bytes are counted too. */
    @Test fun wrongSizesDoNotGetPastTheLimits() {
        val bytes = zipped("a.txt" to "a".repeat(5000))
        val at = String(bytes, Charsets.ISO_8859_1).indexOf("PK\u0001\u0002")
        for (i in 24..27) bytes[at + i] = 0
        val result = import("a.zip", bytes, ArchiveLimits(reservedBytes = 0, totalBytes = 1000))
        assertEquals(ImportResult(emptyList(), listOf(ImportFailure(Reason.TOO_LARGE, "a.zip", true))).failures, result.failures)
        assertNoFiles()
    }

    @Test fun emptyAndDamagedArchivesAreRefused() {
        assertRefused(Reason.NO_TEXT) { import("a.zip", zipped("photo.jpg" to "x")) }
        assertRefused(Reason.NO_TEXT) { import("a.zip", zipped()) }
        val whole = zipped("a/1.html" to page("x"), "a/2.html" to page("y"))
        assertRefused(Reason.DAMAGED) { import("a.zip", whole.copyOf(whole.size / 2)) }
        val packed = gzipped(tarred("1.html" to page("x"), "2.html" to page("y")))
        assertRefused(Reason.DAMAGED) { import("a.tar.gz", packed.copyOf(packed.size / 2)) }
    }

    @Test fun oneBadFileDoesNotStopTheOthers() {
        val result = import("a.zip", zipped("a.pdf" to "no pdf", "b/1.html" to page("x"), "b/2.html" to " ", "b/3.html" to page("z"),
            "c.pdf" to "no pdf", "d/1.html" to "", "d/2.html" to ""))
        assertEquals(listOf("b"), titles(result))
        assertEquals(listOf("1", "3"), chapters("b"))
        assertEquals(setOf("2.html, 1.html", "a.pdf, c.pdf"), result.failures.map { it.name }.toSet())
        assertFalse(File(internal, "d").exists())
    }

    @Test fun chapterFilesWithTheSameNameAreAllKept() {
        val result = import("a.zip", zipped("b/one two.html" to page("x"), "b/one_two.html" to page("y"), "b/ONE TWO.txt" to "z"))
        assertEquals(3, result.novels.single().chapterCount)
        assertEquals(listOf("0001", "0002", "0003"), chapters("b").map { it.take(4) }.sorted())
    }

    @Test fun otherCharacterSetsAreStoredInUtf8() {
        val old = Charset.forName("windows-1256")
        val html = "<html><head><meta charset=\"windows-1256\"></head><body><p>$ARABIC</p></body></html>"
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                for (name in listOf("1.html", "2.html")) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(html.toByteArray(old))
                    zip.closeEntry()
                }
            }
        }.toByteArray()
        import("a.zip", bytes)
        assertEquals(html.replace("windows-1256", "utf-8"), File(shared, "a/1.html").readText())
    }

    @Test fun cancelKeepsFinishedNovels() {
        assertThrows(CancellationException::class.java) {
            import("a.zip", zipped("a/1.html" to page("x"), "a/2.html" to page("y"), "b/1.html" to page("x"), "b/2.html" to page("y")),
                onNovel = { name, _, _ -> if (name == "b") throw CancellationException("cancelled") })
        }
        assertEquals(listOf("a"), runBlocking { repository.getNovels() }.map { it.title })
        assertFalse(File(shared, "b").exists())
    }

    @Test fun queueOpensTheFirstNovelAfterTheMessages() = runBlocking {
        BookImports.start(context, listOf(uri("a.zip", zipped("a.pdf" to "no pdf", "b.fb2" to fb2("One"), "c.fb2" to fb2("Two")))))
        withTimeout(20_000) { BookImports.state.first { it !is ImportState.Working } }
        assertEquals("a.pdf", (BookImports.state.value as ImportState.Failed).name)
        BookImports.dismiss()
        assertEquals(ImportState.Done("web_novel_One", 1), BookImports.state.value)
    }

    @Test fun exportedNovelComesBackTheSame() = runBlocking {
        val text = (1..12).joinToString("\n\n") { "Chapter $it\n\nThe miller counted sack $it.\n\nThen he slept." }
        val novel = import("The Mill.txt", text.toByteArray()).novels.single()
        val before = repository.getChapters(novel.id)
        val exported = FileFusionManager.zipNovelFolder(context, novel, before, repository)
        val again = import(exported.name, exported.readBytes()).novels.single()
        val after = repository.getChapters(again.id)
        assertEquals(before.map { File(it.fileUri).readText() }, after.map { File(it.fileUri).readText() })
        assertEquals((1..12).map { "${it.toString().padStart(3, '0')}_Chapter $it" }, after.map { it.title })
        val file = File(after[1].fileUri)
        assertEquals(
            listOf("The miller counted sack 2.", "Then he slept."),
            ChapterParser.parse(content = file.readText(), fileName = file.name).map { it.spokenText },
        )
    }
}
