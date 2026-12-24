package com.novelarrow.reader.data.repository

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.browser.WebNovelDownloader
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArabicChapterIdTest {

    @get:Rule val temp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val names = listOf("باب", "دار", "قلم")
    private lateinit var repository: LibraryRepository

    @Before fun setUp() {
        clear()
        restart()
    }

    @After fun tearDown() {
        clear()
        LibraryRepository.clearCacheForTesting()
    }

    private fun clear() {
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NovelReader").deleteRecursively()
        File(context.filesDir, "NovelReader").deleteRecursively()
    }

    private fun restart() {
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
    }

    private fun write(folder: File) {
        folder.mkdirs()
        names.forEach { File(folder, "$it.txt").writeText("نص $it") }
    }

    /** Stores the chapters with the ids of earlier versions, where equally long names needed a number. */
    private fun storeWithOldIds(novel: Novel, folder: File): List<Chapter> {
        val chapters = names.mapIndexed { index, name ->
            Chapter(
                id = "${novel.id}____" + if (index == 0) "" else "_${index + 1}",
                novelId = novel.id,
                title = name,
                fileUri = File(folder, "$name.txt").absolutePath,
                orderIndex = index,
                lastReadParagraphIndex = index + 5,
                isCompleted = index == 0,
            )
        }
        val stored = novel.copy(chapterCount = 3, currentChapterIndex = 1, currentChapterId = chapters[1].id)
        LibraryRoomDelegate(context).saveDatabase(LibraryDatabase(listOf(stored), mapOf(novel.id to chapters), novel.id))
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
        return chapters
    }

    private fun keepsStoredChapters(novel: Novel, folder: File, action: suspend () -> Unit) = runBlocking {
        write(folder)
        val before = storeWithOldIds(novel, folder)
        action()
        val after = repository.getChapters(novel.id)
        assertEquals(before.map { it.id }, after.map { it.id })
        assertEquals(before.map { it.lastReadParagraphIndex }, after.map { it.lastReadParagraphIndex })
        assertEquals(before.map { it.isCompleted }, after.map { it.isCompleted })
        assertEquals(before[1].id, repository.getNovels().single().currentChapterId)
    }

    private fun downloaded(): Pair<Novel, File> {
        val folder = WebNovelDownloader.getNovelDownloadDirectory(context, "رواية")
        val path = folder.absolutePath
        return Novel(id = "web_novel_رواية", title = "رواية", rootTreeUri = path, isWebNovel = true, subfolderPath = path) to folder
    }

    @Test fun asciiNamesKeepTheirIds() {
        assertEquals("n_chapter_1", LibraryRepository.generateCanonicalChapterId("n", "Chapter 1.html"))
        assertEquals("n_0001_-_it_s_a__b_", LibraryRepository.generateCanonicalChapterId("n", "/x/0001 - It's a “b”.html"))
        assertEquals("n_v1.2-a", LibraryRepository.generateCanonicalChapterId("n", "file:///x/v1.2-A.txt"))
    }

    @Test fun otherNamesGetAStableHash() {
        val ids = names.map { LibraryRepository.generateCanonicalChapterId("n", "$it.html") }
        assertEquals(3, ids.toSet().size)
        ids.forEach { assertTrue(it, it.matches(Regex("n_____[0-9a-f]{8}"))) }
        assertEquals(ids[0], LibraryRepository.generateCanonicalChapterId("n", "/folder/${names[0]}.txt"))
        assertNotEquals(
            LibraryRepository.generateCanonicalChapterId("n", "٣.txt"),
            LibraryRepository.generateCanonicalChapterId("n", "٤.txt"),
        )
    }

    @Test fun webScanKeepsStoredChapters() {
        val (novel, folder) = downloaded()
        keepsStoredChapters(novel, folder) { repository.scanDownloadedWebNovels(forceFullRescan = true) }
    }

    @Test fun commitBatchKeepsStoredChapters() {
        val (novel, folder) = downloaded()
        keepsStoredChapters(novel, folder) { repository.commitBatch("رواية") }
    }

    @Test fun folderScanKeepsStoredChapters() {
        val root = temp.newFolder("library")
        val folder = File(root, "رواية")
        val novel = Novel(id = "folder_1", title = "رواية", rootTreeUri = root.absolutePath, subfolderPath = folder.absolutePath)
        keepsStoredChapters(novel, folder) { repository.scanRootDirectory(root.absolutePath) }
    }
}
