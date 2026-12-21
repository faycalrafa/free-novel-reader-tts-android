package com.novelarrow.reader.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.db.AppDatabase
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ChapterMutationTargetedSyncTest {

    private lateinit var context: Context
    private lateinit var roomDelegate: LibraryRoomDelegate
    private lateinit var handler: ChapterMutationHandler
    private lateinit var tempDirA: File
    private lateinit var tempDirB: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LibraryStateManager.clearCache()
        runBlocking {
            withContext(Dispatchers.IO) {
                AppDatabase.getInstance(context).clearAllTables()
            }
        }
        roomDelegate = LibraryRoomDelegate(context)
        handler = ChapterMutationHandler(
            context = context,
            roomDelegate = roomDelegate,
            json = Json { ignoreUnknownKeys = true; prettyPrint = false }
        )
        tempDirA = File(context.cacheDir, "novel_a_${System.nanoTime()}").apply { mkdirs() }
        tempDirB = File(context.cacheDir, "novel_b_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        runBlocking {
            BackgroundPersistenceQueue.flushForTesting()
        }
        LibraryStateManager.clearCache()
        runBlocking {
            withContext(Dispatchers.IO) {
                AppDatabase.getInstance(context).clearAllTables()
            }
        }
        tempDirA.deleteRecursively()
        tempDirB.deleteRecursively()
    }

    @Test
    fun updateChapterProgress_emitsProgressUpdatedNotLibraryChanged() = runBlocking {
        val novel = Novel(
            id = "novel-a",
            title = "Novel A",
            rootTreeUri = tempDirA.absolutePath,
            chapterCount = 2,
            completedCount = 0,
            currentChapterIndex = 0,
            currentChapterId = "ch-a-0",
            lastUpdated = 100L
        )
        val chapters = listOf(
            Chapter(
                id = "ch-a-0",
                novelId = "novel-a",
                title = "Chapter 1",
                fileUri = File(tempDirA, "ch1.txt").absolutePath,
                orderIndex = 0,
                lastReadParagraphIndex = 0,
                lastScrollOffset = 0,
                isCompleted = false
            ),
            Chapter(
                id = "ch-a-1",
                novelId = "novel-a",
                title = "Chapter 2",
                fileUri = File(tempDirA, "ch2.txt").absolutePath,
                orderIndex = 1,
                lastReadParagraphIndex = 0,
                lastScrollOffset = 0,
                isCompleted = false
            )
        )

        withContext(Dispatchers.IO) {
            roomDelegate.saveNovelWithChaptersDiffed(novel, chapters)
        }
        LibraryStateManager.novelsCache = listOf(novel)
        LibraryStateManager.chaptersCache[novel.id] = chapters

        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(5000L) {
                LibraryStateManager.libraryUpdateEvents.first()
            }
        }

        val updated = handler.updateChapterProgress(
            novelId = "novel-a",
            chapterIndex = 1,
            paragraphIndex = 7,
            scrollOffset = 120,
            isCompleted = true
        )

        val event = eventDeferred.await()
        assertTrue(event is LibraryUpdateEvent.ProgressUpdated)
        val progressEvent = event as LibraryUpdateEvent.ProgressUpdated
        assertEquals("novel-a", progressEvent.novelId)
        assertEquals(1, progressEvent.chapterIndex)
        assertEquals("ch-a-1", progressEvent.chapterId)
        assertEquals(7, progressEvent.paragraphIndex)
        assertTrue(progressEvent.isCompleted)
        assertEquals(1, updated?.currentChapterIndex)
        assertEquals(1, updated?.completedCount)
    }

    @Test
    fun toggleChapterReadStatus_preservesOtherNovelCaches() = runBlocking {
        val novelA = Novel(
            id = "novel-a",
            title = "Novel A",
            rootTreeUri = tempDirA.absolutePath,
            chapterCount = 1,
            completedCount = 0,
            currentChapterIndex = 0,
            currentChapterId = "ch-a-0",
            lastUpdated = 100L
        )
        val novelB = Novel(
            id = "novel-b",
            title = "Novel B",
            rootTreeUri = tempDirB.absolutePath,
            chapterCount = 1,
            completedCount = 0,
            currentChapterIndex = 0,
            currentChapterId = "ch-b-0",
            lastUpdated = 100L
        )
        val chaptersA = listOf(
            Chapter(
                id = "ch-a-0",
                novelId = "novel-a",
                title = "Chapter A1",
                fileUri = File(tempDirA, "ch1.txt").absolutePath,
                orderIndex = 0,
                isCompleted = false
            )
        )
        val chaptersB = listOf(
            Chapter(
                id = "ch-b-0",
                novelId = "novel-b",
                title = "Chapter B1",
                fileUri = File(tempDirB, "ch1.txt").absolutePath,
                orderIndex = 0,
                isCompleted = false
            )
        )

        withContext(Dispatchers.IO) {
            roomDelegate.saveNovelWithChaptersDiffed(novelA, chaptersA)
            roomDelegate.saveNovelWithChaptersDiffed(novelB, chaptersB)
        }
        LibraryStateManager.novelsCache = listOf(novelA, novelB)
        LibraryStateManager.chaptersCache[novelA.id] = chaptersA
        LibraryStateManager.chaptersCache[novelB.id] = chaptersB

        val (updatedNovel, updatedChapters) = handler.toggleChapterReadStatus("novel-a", "ch-a-0")

        assertEquals(1, updatedNovel?.completedCount)
        assertTrue(updatedChapters.first().isCompleted)
        assertSame(
            "Novel B's cached chapter list instance must remain untouched",
            chaptersB,
            LibraryStateManager.chaptersCache[novelB.id]
        )
        assertTrue(LibraryStateManager.chaptersCache[novelA.id]?.first()?.isCompleted == true)
    }
}
