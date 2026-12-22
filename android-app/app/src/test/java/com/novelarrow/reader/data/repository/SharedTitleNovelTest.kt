package com.novelarrow.reader.data.repository

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.browser.WebNovelDownloader
import com.novelarrow.reader.data.model.Chapter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** A folder novel that also gets downloads under the same title keeps the chapters of both places. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedTitleNovelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var repository: LibraryRepository
    private lateinit var folder: File
    private lateinit var novelId: String
    private lateinit var currentId: String

    @Before
    fun setUp() {
        deleteDownloads()
        restart()
    }

    @After
    fun tearDown() {
        deleteDownloads()
        LibraryRepository.clearCacheForTesting()
    }

    private fun deleteDownloads() {
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NovelReader").deleteRecursively()
        File(context.filesDir, "NovelReader").deleteRecursively()
    }

    private fun restart() {
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
    }

    private fun writeChapters(dir: File, range: IntRange) {
        dir.mkdirs()
        for (i in range) File(dir, "Chapter $i.txt").writeText("Text of chapter $i")
    }

    private suspend fun download(number: Int, title: String = "Alpha"): File {
        val dir = WebNovelDownloader.getNovelDownloadDirectory(context, title)
        writeChapters(dir, number..number)
        val file = File(dir, "Chapter $number.txt")
        repository.addDownloadedChapter(title, file, "Chapter $number", number, "https://example.com/$number")
        return file
    }

    /** Folder novel with chapters 1..5, reading chapter 2, plus chapter 6 downloaded under the same title. */
    private suspend fun createSharedNovel(): File {
        val root = tempFolder.newFolder("library")
        folder = File(root, "Alpha")
        writeChapters(folder, 1..5)
        novelId = repository.scanRootDirectory(root.absolutePath).first { it.title == "Alpha" }.id
        repository.updateChapterProgress(novelId, 1, 7, 3, isCompleted = false)
        currentId = repository.getChapters(novelId)[1].id
        val file = download(6)
        restart()
        return file
    }

    private suspend fun assertChapters(vararg numbers: Int) {
        restart()
        val novel = repository.getNovels().single { it.title == "Alpha" }
        val chapters = repository.getChapters(novelId)
        assertEquals(novelId, novel.id)
        assertEquals(numbers.map { "Chapter $it" }, chapters.map { it.title })
        assertEquals(chapters.indices.toList(), chapters.map { it.orderIndex })
        assertEquals(numbers.size, novel.chapterCount)
        assertEquals(currentId, novel.currentChapterId)
        assertEquals(currentId, chapters[novel.currentChapterIndex].id)
        assertEquals(7, chapters.first { it.id == currentId }.lastReadParagraphIndex)
        assertEquals(folder.parent, novel.rootTreeUri)
        assertEquals(folder.path, novel.subfolderPath)
        assertFalse(novel.isWebNovel)
        assertFalse(novel.isLooseRootFiles)
    }

    private fun scansKeepAllChapters(force: Boolean) = runBlocking {
        createSharedNovel()
        repeat(2) {
            repository.scanDownloadedWebNovels(forceFullRescan = force)
            assertChapters(1, 2, 3, 4, 5, 6)
            repository.refreshAllLinkedFolders(forceFullRescan = force)
            assertChapters(1, 2, 3, 4, 5, 6)
        }
    }

    @Test
    fun scansKeepChaptersOfBothPlaces() = scansKeepAllChapters(force = false)

    @Test
    fun forcedScansKeepChaptersOfBothPlaces() = scansKeepAllChapters(force = true)

    @Test
    fun commitBatchKeepsFolderChapters() = runBlocking {
        createSharedNovel()
        repository.commitBatch("Alpha")
        assertChapters(1, 2, 3, 4, 5, 6)
    }

    @Test
    fun readingDownloadedChapterSurvivesBothScans() = runBlocking {
        createSharedNovel()
        repository.updateChapterProgress(novelId, 5, 7, 0, isCompleted = false)
        currentId = repository.getChapters(novelId)[5].id
        repository.scanDownloadedWebNovels(forceFullRescan = true)
        assertChapters(1, 2, 3, 4, 5, 6)
        repository.refreshAllLinkedFolders(forceFullRescan = true)
        assertChapters(1, 2, 3, 4, 5, 6)
    }

    /** A novel that joins the library while the linked folders are scanned is refreshed on its own afterwards. */
    @Test
    fun singleNovelRefreshKeepsDownloadedChapters() = runBlocking {
        createSharedNovel()
        repository.updateChapterProgress(novelId, 5, 9, 4, isCompleted = true)
        repository.updateChapterProgress(novelId, 1, 7, 3, isCompleted = false)
        val downloadedId = repository.getChapters(novelId)[5].id
        val otherRoot = tempFolder.newFolder("other")
        writeChapters(File(otherRoot, "Beta"), 1..2)
        repository.scanRootDirectory(otherRoot.absolutePath)
        assertTrue(File(folder, "Chapter 4.txt").delete())
        repository.archiveNovel(novelId)

        var restored = false
        repository.refreshAllLinkedFolders(
            onProgress = { _, _, _ ->
                if (!restored) {
                    restored = true
                    runBlocking { repository.restoreNovel(novelId) }
                }
            },
            forceFullRescan = true
        )
        assertTrue(restored)
        assertChapters(1, 2, 3, 5, 6)
        val downloaded = repository.getChapters(novelId).last()
        assertEquals(downloadedId, downloaded.id)
        assertEquals(9, downloaded.lastReadParagraphIndex)
        assertTrue(downloaded.isCompleted)
    }

    @Test
    fun deletedFilesAreRemovedByTheScanOfTheirOwnPlace() = runBlocking {
        val downloaded = createSharedNovel()
        download(7)
        repository.refreshEntireLibrary()
        assertChapters(1, 2, 3, 4, 5, 6, 7)

        assertTrue(File(folder, "Chapter 4.txt").delete())
        repository.refreshAllLinkedFolders()
        assertChapters(1, 2, 3, 5, 6, 7)

        assertTrue(downloaded.delete())
        repository.scanDownloadedWebNovels()
        assertChapters(1, 2, 3, 5, 7)
    }

    @Test
    fun unchangedPlacesAreNotRebuiltOnTheNextStart() = runBlocking {
        createSharedNovel()
        repository.refreshEntireLibrary()
        restart()
        val chapters = repository.getChapters(novelId)
        repeat(2) {
            repository.refreshEntireLibrary()
            assertSame(chapters, repository.getChapters(novelId))
        }
    }

    @Test
    fun downloadKeepsOtherFolderNovelWithTheSameTitle() = runBlocking {
        val ids = listOf("one", "two").map { name ->
            val root = tempFolder.newFolder(name)
            writeChapters(File(root, "Alpha"), 1..3)
            repository.scanRootDirectory(root.absolutePath)
                .first { it.subfolderPath == File(root, "Alpha").path }.id
        }
        download(4)
        repository.commitBatch("Alpha")
        val other = ids.first { runBlocking { repository.getChapters(it).size } == 3 }
        repository.updateChapterProgress(other, 0, 1, 0, isCompleted = false)
        restart()
        repository.refreshEntireLibrary()
        restart()
        assertEquals(ids.toSet(), repository.getNovels().map { it.id }.toSet())
        assertEquals(listOf(3, 4), ids.map { repository.getChapters(it).size }.sorted())
    }

    @Test
    fun chaptersOfADeletedDownloadFolderAreRemoved() = runBlocking {
        val external = WebNovelDownloader.getNovelDownloadDirectory(context, "Beta")
        val internal = File(context.filesDir, "NovelReader/Beta")
        writeChapters(external, 1..2)
        writeChapters(internal, 3..3)
        val id = repository.scanDownloadedWebNovels().single { it.title == "Beta" }.id
        assertEquals(3, repository.getChapters(id).size)

        internal.deleteRecursively()
        repository.scanDownloadedWebNovels()
        assertEquals(listOf("Chapter 1", "Chapter 2"), repository.getChapters(id).map { it.title })
    }

    private fun chapter(id: String, title: String, uri: String, paragraph: Int = 0) = Chapter(
        id = id, novelId = "n", title = title, fileUri = uri, orderIndex = 0, lastReadParagraphIndex = paragraph
    )

    @Test
    fun mergeKeepsStoredIdsAndNeverListsAFileOrTitleTwice() {
        val stored = listOf(
            chapter("s1", "Chapter 1", "file:///books/a/Chapter 1.txt", paragraph = 4),
            chapter("s2", "Chapter 2", "/other/Chapter 2.txt", paragraph = 9),
            chapter("s3", "Chapter 3", "/books/a/Chapter 3.txt"),
            chapter("s10", "Chapter 10", "content://docs/10"),
            chapter("s11", "Chapter 11", "/books/ab/Chapter 11.txt")
        )
        val scanned = listOf(
            chapter("x1", "Chapter 1", "/books/a/Chapter 1.txt"),
            chapter("x2", "chapter 2", "/books/a/Chapter 2.txt"),
            chapter("s10", "Chapter 4", "/books/a/Chapter 4.txt")
        )
        val merged = StoredChapterMerger.merge(scanned, stored, listOf("/books/a"))
        assertEquals(listOf("s1", "s2", "s10_2", "s10", "s11"), merged.map { it.id })
        assertEquals(listOf(4, 9, 0, 0, 0), merged.map { it.lastReadParagraphIndex })
        assertEquals("/books/a/Chapter 2.txt", merged[1].fileUri)
        assertEquals(listOf(0, 1, 2, 3, 4), merged.map { it.orderIndex })
    }
}
