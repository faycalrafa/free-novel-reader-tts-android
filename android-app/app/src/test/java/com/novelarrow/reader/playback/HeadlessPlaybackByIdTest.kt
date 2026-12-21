package com.novelarrow.reader.playback

import android.app.Application
import android.os.Looper
import androidx.media3.session.MediaLibraryService
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.LibraryStateManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeadlessPlaybackByIdTest {

    private lateinit var app: Application
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        LibraryRepository.clearCacheForTesting()
        tempDir = File(app.cacheDir, "headless_playback_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        AudioPlaybackCoordinator.libraryRepository = null
        LibraryRepository.clearCacheForTesting()
        tempDir.deleteRecursively()
    }

    @Test
    fun novelAudioPlaybackService_extendsMediaLibraryService() {
        assertTrue(
            "NovelAudioPlaybackService must extend MediaLibraryService",
            MediaLibraryService::class.java.isAssignableFrom(NovelAudioPlaybackService::class.java)
        )
    }

    @Test
    fun playNovelChapterById_loadsAndStartsCorrectChapter() = runBlocking {
        val ch1File = File(tempDir, "chapter_1.txt").apply {
            writeText("First chapter opening paragraph with enough words to stay intact.")
        }
        val ch2File = File(tempDir, "chapter_2.txt").apply {
            writeText(
                "Second chapter opening paragraph with plenty of words for TTS playback.\n\n" +
                    "Second chapter second paragraph with plenty of words for TTS playback."
            )
        }

        val novel = Novel(
            id = "novel-headless-1",
            title = "Headless Test Novel",
            rootTreeUri = tempDir.absolutePath,
            chapterCount = 2,
            currentChapterIndex = 0,
            currentChapterId = "ch-1"
        )
        val ch1 = Chapter(
            id = "ch-1",
            novelId = novel.id,
            title = "Chapter 1",
            fileUri = ch1File.absolutePath,
            orderIndex = 0
        )
        val ch2 = Chapter(
            id = "ch-2",
            novelId = novel.id,
            title = "Chapter 2",
            fileUri = ch2File.absolutePath,
            orderIndex = 1,
            lastReadParagraphIndex = 1
        )

        LibraryStateManager.novelsCache = listOf(novel)
        LibraryStateManager.chaptersCache[novel.id] = listOf(ch1, ch2)
        LibraryStateManager.cacheInitialized = true

        val repo = LibraryRepository(app)
        AudioPlaybackCoordinator.libraryRepository = repo

        val completed = AtomicBoolean(false)
        val resultRef = AtomicReference<Boolean?>(null)

        AudioPlaybackCoordinator.playNovelChapterById(
            novelId = novel.id,
            chapterId = ch2.id,
            startParagraphIndex = 1,
            autoPlay = false,
            onComplete = { ok ->
                resultRef.set(ok)
                completed.set(true)
            }
        )

        val deadline = System.currentTimeMillis() + 10_000L
        while (!completed.get() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20L)
        }

        assertTrue("playNovelChapterById timed out before calling onComplete", completed.get())
        assertEquals(true, resultRef.get())

        val progress = AudioPlaybackCoordinator.playbackProgressState.value
        assertEquals(PlaybackSource.READER, progress.source)
        assertEquals(novel.id, progress.novelId)
        assertEquals(novel.title, progress.novelTitle)
        assertEquals(ch2.id, progress.chapterId)
        assertEquals(ch2.title, progress.chapterTitle)
        assertEquals(1, progress.chapterIndex)
        assertEquals(2, progress.totalChapters)
        assertEquals(1, progress.currentParagraphIndex)
        assertNotNull(progress.currentParagraphText)
        assertTrue(progress.currentParagraphText.contains("second paragraph", ignoreCase = true))
        assertEquals(novel.id, repo.getLastActiveNovelId())
    }
}
