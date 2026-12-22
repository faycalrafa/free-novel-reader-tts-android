package com.novelarrow.reader.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Stored chapters, the last read novel and reading progress must survive restarts, scans and downloads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgressSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var repository: LibraryRepository

    @Before
    fun setUp() = restart()

    @After
    fun tearDown() = LibraryRepository.clearCacheForTesting()

    private fun restart() {
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
    }

    private fun writeChapters(dir: File, range: IntRange) {
        dir.mkdirs()
        for (i in range) File(dir, "Chapter $i.txt").writeText("Text of chapter $i")
    }

    /** Imports a root holding one folder per title and returns title -> novel id. */
    private suspend fun importRoot(root: File, chapters: Int, vararg titles: String): Map<String, String> {
        titles.forEach { writeChapters(File(root, it), 1..chapters) }
        return repository.scanRootDirectory(root.absolutePath).associate { it.title to it.id }
    }

    @Test
    fun lastReadNovelSurvivesRestart() = runBlocking {
        val ids = importRoot(tempFolder.newFolder("root"), 3, "Alpha", "Beta")
        for (title in listOf("Alpha", "Beta")) {
            val id = ids.getValue(title)
            repository.updateChapterProgress(id, 1, 7, 0, isCompleted = false)
            restart()
            assertEquals(id, repository.getLastActiveNovelId())
            assertEquals(7, repository.getChapters(id)[1].lastReadParagraphIndex)
        }
    }

    @Test
    fun refreshWithChangedOtherFolderKeepsActiveNovel() = runBlocking {
        val root = tempFolder.newFolder("root")
        val ids = importRoot(root, 3, "Alpha", "Beta")
        for ((active, other) in listOf("Alpha" to "Beta", "Beta" to "Alpha")) {
            val activeId = ids.getValue(active)
            repository.updateChapterProgress(activeId, 2, 4, 0, isCompleted = false)
            writeChapters(File(root, other), 4..5)
            File(root, other).resolve("Extra $active.txt").writeText("More")
            restart()
            repository.refreshAllLinkedFolders()
            assertEquals(activeId, repository.getLastActiveNovelId())
            assertTrue(repository.getChapters(ids.getValue(other)).size > 5)
            restart()
            assertEquals(activeId, repository.getLastActiveNovelId())
        }
    }

    @Test
    fun downloadKeepsActiveNovelAndCurrentChapter() = runBlocking {
        val activeId = importRoot(tempFolder.newFolder("root"), 3, "Alpha").getValue("Alpha")
        repository.updateChapterProgress(activeId, 1, 5, 0, isCompleted = false)

        val dir = com.novelarrow.reader.data.browser.WebNovelDownloader.getNovelDownloadDirectory(context, "Web Story")
        writeChapters(dir, 1..2)
        val file = File(dir, "Chapter 1.txt")
        repository.addDownloadedChapter("Web Story", file, "Chapter 1", 1, "https://example.com/1")
        assertEquals(activeId, repository.getLastActiveNovelId())
        repository.commitBatch("Web Story")

        restart()
        assertEquals(activeId, repository.getLastActiveNovelId())
        assertEquals(1, repository.getNovel(activeId)?.currentChapterIndex)
        assertEquals(2, repository.getNovels().first { it.title == "Web Story" }.chapterCount)
    }

    @Test
    fun progressMadeDuringScanIsKept() = runBlocking {
        val root = tempFolder.newFolder("root")
        val id = importRoot(root, 5, "Alpha").getValue("Alpha")
        repository.updateChapterProgress(id, 0, 1, 0, isCompleted = false)
        writeChapters(File(root, "Alpha"), 6..6)
        val targetId = repository.getChapters(id)[3].id
        Thread.sleep(5)

        var progressed = false
        repository.refreshAllLinkedFolders { current, total, _ ->
            // The last report comes after the files were reconciled and before the commit.
            if (!progressed && total > 0 && current == total) {
                progressed = true
                runBlocking { repository.updateChapterProgress(id, 3, 12, 34, isCompleted = true) }
            }
        }

        assertTrue(progressed)
        restart()
        val chapters = repository.getChapters(id)
        val novel = repository.getNovel(id)!!
        assertEquals(6, chapters.size)
        assertEquals(targetId, novel.currentChapterId)
        assertEquals(targetId, chapters[novel.currentChapterIndex].id)
        val chapter = chapters.first { it.id == targetId }
        assertEquals(12, chapter.lastReadParagraphIndex)
        assertEquals(34, chapter.lastScrollOffset)
        assertTrue(chapter.isCompleted)
        assertEquals(1, novel.completedCount)
    }

    @Test
    fun deletingOneOfTwentyChaptersLeavesNineteenAfterRestart() = runBlocking {
        val id = importRoot(tempFolder.newFolder("root"), 20, "Alpha").getValue("Alpha")
        repository.updateChapterProgress(id, 10, 3, 0, isCompleted = false)
        val chapters = repository.getChapters(id)

        repository.deleteChapter(id, chapters[2].id)
        restart()
        assertEquals(19, repository.getChapters(id).size)
        assertEquals(chapters[10].id, repository.getNovel(id)?.currentChapterId)
        assertEquals(9, repository.getNovel(id)?.currentChapterIndex)

        repository.deleteChapter(id, chapters[10].id)
        restart()
        assertEquals(18, repository.getChapters(id).size)
        assertEquals(chapters[11].id, repository.getNovel(id)?.currentChapterId)
    }

    @Test
    fun renamingNovelKeepsItsChaptersAfterRestart() = runBlocking {
        val id = importRoot(tempFolder.newFolder("root"), 12, "Alpha", "Beta").getValue("Alpha")
        repository.updateNovelTitle(id, "Renamed")
        restart()
        assertEquals("Renamed", repository.getNovel(id)?.title)
        assertEquals(12, repository.getChapters(id).size)
    }

    @Test
    fun progressFollowsChapterIdWhenIndexIsStale() = runBlocking {
        val id = importRoot(tempFolder.newFolder("root"), 5, "Alpha").getValue("Alpha")
        val target = repository.getChapters(id)[3]
        val novel = repository.updateChapterProgress(id, 0, 9, 0, isCompleted = false, chapterId = target.id)
        assertEquals(3, novel?.currentChapterIndex)
        repository.updateChapterProgress(id, 1, 2, 0, isCompleted = false, chapterId = "missing")
        restart()
        val chapters = repository.getChapters(id)
        assertEquals(9, chapters[3].lastReadParagraphIndex)
        assertEquals(2, chapters[1].lastReadParagraphIndex)
        assertNotEquals(9, chapters[0].lastReadParagraphIndex)
    }

    @Test
    fun downloadIntoFolderNovelWithSameTitleKeepsOldAndNewChapters() = runBlocking {
        val id = importRoot(tempFolder.newFolder("root"), 3, "Alpha").getValue("Alpha")
        repository.updateChapterProgress(id, 1, 5, 0, isCompleted = false)
        val oldIds = repository.getChapters(id).map { it.id }

        val dir = com.novelarrow.reader.data.browser.WebNovelDownloader.getNovelDownloadDirectory(context, "Alpha")
        writeChapters(dir, 4..5)
        for (n in 4..5) {
            repository.addDownloadedChapter("Alpha", File(dir, "Chapter $n.txt"), "Chapter $n", n, "https://example.com/$n")
        }
        val expectedTitles = (1..5).map { "Chapter $it" }

        restart()
        assertEquals(expectedTitles, repository.getChapters(id).map { it.title })

        repository.commitBatch("Alpha")
        restart()
        val chapters = repository.getChapters(id)
        assertEquals(listOf(id), repository.getNovels().filter { it.title == "Alpha" }.map { it.id })
        assertEquals(expectedTitles, chapters.map { it.title })
        assertEquals(oldIds, chapters.take(3).map { it.id })
        assertTrue(chapters.all { it.novelId == id })
        assertEquals(5, chapters[1].lastReadParagraphIndex)
        assertEquals(oldIds[1], repository.getNovel(id)?.currentChapterId)
    }
}
