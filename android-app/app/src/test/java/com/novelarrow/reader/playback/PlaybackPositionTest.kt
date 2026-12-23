package com.novelarrow.reader.playback

import android.app.Application
import android.os.Looper
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.LibraryStateManager
import com.novelarrow.reader.data.repository.LibraryUpdateEvent
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.ui.reader.ReaderUiState
import com.novelarrow.reader.ui.reader.delegate.ReaderContentLoader
import com.novelarrow.reader.ui.reader.delegate.ReaderPlaybackDelegate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** The player decides what plays next from its own position, whatever the reader has on screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackPositionTest {

    private lateinit var app: Application
    private lateinit var tempDir: File
    private lateinit var repository: LibraryRepository
    private lateinit var readerScope: CoroutineScope
    private lateinit var uiState: MutableStateFlow<ReaderUiState>
    private lateinit var loader: ReaderContentLoader
    private lateinit var reader: ReaderPlaybackDelegate

    private val player get() = AudioPlaybackCoordinator
    private val progress get() = AudioPlaybackCoordinator.playbackProgressState.value

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        LibraryRepository.clearCacheForTesting()
        tempDir = File(app.cacheDir, "playback_position_${System.nanoTime()}").apply { mkdirs() }
        player.initialize(app)
        repository = LibraryRepository(app)
        player.libraryRepository = repository
        player.stop()
        // Stopping stores the previous test's position; that must not overwrite the library stored below.
        settle()
        runBlocking { repository.getNovels() }

        readerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        uiState = MutableStateFlow(ReaderUiState())
        loader = ReaderContentLoader(readerScope, uiState, repository) { reader }
        reader = ReaderPlaybackDelegate(
            application = app,
            scope = readerScope,
            uiState = uiState,
            settingsRepository = SettingsRepository(app),
            saveCurrentChapterProgress = { loader.saveCurrentChapterProgress() },
            syncActiveProgress = { _, _, _, _, _ -> },
            selectChapter = { index, fromStart -> loader.selectChapter(index, fromStart) },
            reloadCurrentChapter = {}
        )
    }

    @After
    fun tearDown() {
        player.stop()
        settle()
        readerScope.cancel()
        LibraryRepository.clearCacheForTesting()
        tempDir.deleteRecursively()
    }

    private fun settle() {
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20L)
        }
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000L
        while (!condition()) {
            assertTrue("Timed out waiting for $what, player is at $progress", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10L)
        }
    }

    private fun text(novel: String, chapter: Int, paragraph: Int) =
        "Novel $novel chapter $chapter paragraph $paragraph has easily more than ten words in it."

    private fun chapter(novel: String, number: Int, orderIndex: Int, lastRead: Int = 0): Chapter {
        val file = File(tempDir, "$novel-$number.txt")
        file.writeText((0..9).joinToString("\n\n") { text(novel, number, it) })
        return Chapter(
            id = "$novel-$number", novelId = novel, title = "Chapter $number",
            fileUri = file.absolutePath, orderIndex = orderIndex, lastReadParagraphIndex = lastRead
        )
    }

    private fun store(novel: String, numbers: List<Int>, currentIndex: Int = 0, lastRead: Int = 0): Novel {
        val chapters = numbers.mapIndexed { index, number ->
            chapter(novel, number, index, if (index == currentIndex) lastRead else 0)
        }
        val stored = Novel(
            id = novel, title = "Title $novel", rootTreeUri = tempDir.absolutePath, chapterCount = chapters.size,
            currentChapterIndex = currentIndex, currentChapterId = chapters[currentIndex].id
        )
        LibraryStateManager.novelsCache = LibraryStateManager.novelsCache.orEmpty().filter { it.id != novel } + stored
        LibraryStateManager.chaptersCache[novel] = chapters
        LibraryStateManager.cacheInitialized = true
        return stored
    }

    private fun play(novel: String, number: Int, paragraph: Int = 0) {
        player.playNovelChapterById(novel, "$novel-$number", paragraph)
        waitUntil("$novel-$number to play") { player.isPlaying && progress.chapterId == "$novel-$number" }
    }

    private fun openInReader(novel: Novel) {
        loader.selectNovel(novel)
        waitUntil("${novel.id} on screen") {
            val state = uiState.value
            state.currentNovel?.id == novel.id && !state.isLoading && state.paragraphs.isNotEmpty()
        }
        settle()
    }

    /** The save of a finished paragraph reaches the reader after the voice has started the next one. */
    @Test
    fun lateProgressSaveDoesNotMoveTheHighlightBack() {
        val a = store("A", listOf(1, 2), lastRead = 3)
        openInReader(a)
        play("A", 1, paragraph = 4)
        loader.syncActiveProgress("A", 0, "A-1", 4, false)

        loader.onProgressStored(LibraryUpdateEvent.ProgressUpdated("A", 0, "A-1", paragraphIndex = 3, isCompleted = false))
        assertEquals("highlight", 4, uiState.value.currentParagraphIndex)

        loader.onProgressStored(LibraryUpdateEvent.ProgressUpdated("A", 0, "A-1", paragraphIndex = 9, isCompleted = true))
        assertEquals(4, uiState.value.currentParagraphIndex)
        assertTrue("a finished chapter is still ticked off", uiState.value.chapters[0].isCompleted)

        player.pause()
        settle()
        loader.onProgressStored(LibraryUpdateEvent.ProgressUpdated("A", 0, "A-1", paragraphIndex = 6, isCompleted = false))
        assertEquals("without playback the stored place counts", 6, uiState.value.currentParagraphIndex)
    }

    @Test
    fun nextStaysInPlayingNovelWhileAnotherIsOpenInReader() = runBlocking {
        store("A", (1..40).toList(), currentIndex = 29)
        val b = store("B", (1..5).toList(), currentIndex = 2, lastRead = 4)
        play("A", 30, paragraph = 6)
        openInReader(b)

        assertFalse("Play in the reader must start B, not pause A", uiState.value.isPlaying)
        assertTrue(player.isPlaying)
        assertEquals("A-30", progress.chapterId)

        player.nextChapter()
        waitUntil("A-31") { progress.chapterId == "A-31" }
        assertEquals("A", progress.novelId)
        assertEquals("Title A", progress.novelTitle)
        assertEquals(30, progress.chapterIndex)
        assertEquals(text("A", 31, 0), progress.currentParagraphText)

        player.pause()
        settle()
        val chaptersA = repository.getChapters("A")
        assertEquals("A-31", repository.getNovel("A")?.currentChapterId)
        assertTrue(chaptersA.filter { it.id != "A-30" }.all { it.lastReadParagraphIndex == 0 })
        assertEquals("B-3", repository.getNovel("B")?.currentChapterId)
        assertEquals(4, repository.getChapters("B")[2].lastReadParagraphIndex)
    }

    @Test
    fun nextIsFollowingChapterAfterChaptersWereAddedBefore() {
        store("A", listOf(10, 11, 12))
        play("A", 11)
        store("A", listOf(7, 8, 9, 10, 11, 12))

        player.nextChapter()
        waitUntil("A-12") { progress.chapterId == "A-12" }
        assertEquals(5, progress.chapterIndex)
        assertEquals(6, progress.totalChapters)
    }

    @Test
    fun removedCurrentChapterMovesToNearestNeighbours() {
        store("A", listOf(1, 2, 3, 4, 5))
        play("A", 3)
        store("A", listOf(1, 2, 4, 5))
        player.nextChapter()
        waitUntil("A-4") { progress.chapterId == "A-4" }

        store("A", listOf(1, 2, 3, 4, 5))
        play("A", 3)
        store("A", listOf(1, 2, 4, 5))
        player.previousChapter()
        waitUntil("A-2") { progress.chapterId == "A-2" }
    }

    @Test
    fun pauseDuringChangeStaysPausedAndPlayContinuesWithTarget() {
        store("A", listOf(1, 2, 3, 4))
        play("A", 2)
        player.nextChapter()
        player.pause()
        settle()
        assertFalse(player.isPlaying)
        assertFalse(progress.isPlaying)
        assertEquals("A-2", progress.chapterId)

        player.play()
        waitUntil("A-3") { progress.chapterId == "A-3" }
        assertTrue(player.isPlaying)
        settle()
        assertEquals("A-3", progress.chapterId)
    }

    @Test
    fun readerPlayButtonContinuesWithInterruptedTarget() {
        val a = store("A", listOf(1, 2, 3, 4), currentIndex = 1)
        play("A", 2)
        openInReader(a)
        assertTrue(uiState.value.isPlaying)
        reader.nextChapter()
        reader.pauseTts()
        settle()
        reader.togglePlayPause()
        waitUntil("A-3") { progress.chapterId == "A-3" }
        assertTrue(player.isPlaying)
    }

    @Test
    fun startingAnotherChapterForgetsInterruptedTarget() {
        store("A", listOf(1, 2, 3, 4))
        play("A", 1)
        player.nextChapter()
        player.pause()
        play("A", 4)
        player.pause()
        player.play()
        settle()
        assertEquals("A-4", progress.chapterId)
    }

    @Test
    fun twoQuickNextsAdvanceTwoChapters() {
        store("A", (1..6).toList())
        play("A", 2)
        player.nextChapter()
        player.nextChapter()
        waitUntil("A-4") { progress.chapterId == "A-4" }
        settle()
        assertEquals("A-4", progress.chapterId)
        assertTrue(player.isPlaying)
    }

    @Test
    fun nextOnLastChapterPauses() {
        store("A", listOf(1, 2))
        play("A", 2)
        player.nextChapter()
        waitUntil("pause at the end") { !player.isPlaying }
        assertEquals("A-2", progress.chapterId)
    }

    @Test
    fun restoredParagraphTextEqualsSavedText() = runBlocking {
        val stored = store("A", listOf(1, 2, 3), currentIndex = 1)
        // Short lines are merged when playing; an unmerged restore would point at another text.
        File(tempDir, "A-2.txt").writeText((0..9).joinToString("\n\n") { "Short line $it.\n\n${text("A", 2, it)}" })
        play("A", 2, paragraph = 5)
        val savedText = progress.currentParagraphText
        player.pause()
        settle()
        player.stop()
        // The stored index is stale, the id is right.
        LibraryStateManager.novelsCache = listOf(stored.copy(currentChapterIndex = 0, currentChapterId = "A-2"))

        var restored = false
        player.restoreLastHearingSession(autoPlay = false) { restored = true }
        waitUntil("restored session") { restored }
        assertEquals("A-2", progress.chapterId)
        assertEquals(5, progress.currentParagraphIndex)
        assertTrue(savedText.isNotBlank())
        assertEquals(savedText, progress.currentParagraphText)
        assertFalse(player.isPlaying)
    }

    @Test
    fun chapterOpenedWhilePausedIsWhatPlays() {
        store("A", listOf(1, 2, 3))
        val b = store("B", listOf(1, 2, 3), currentIndex = 1, lastRead = 4)
        play("A", 3)
        player.pause()
        openInReader(b)
        assertFalse(player.isPlaying)
        assertEquals("B-2", progress.chapterId)

        player.play()
        settle()
        assertTrue(player.isPlaying)
        assertEquals("B-2", progress.chapterId)
        assertEquals(text("B", 2, 4), progress.currentParagraphText)
    }

    @Test
    fun openedChapterNeverReplacesBrowserSession() {
        val b = store("B", listOf(1, 2, 3))
        val page = listOf(Paragraph(index = 0, rawText = "Web page text", spokenText = "Web page text"))
        player.playBrowserParagraphs(app, "Web page", page, 0, isPreMerged = true)
        player.pause()
        openInReader(b)
        assertEquals(PlaybackSource.BROWSER, progress.source)
        assertEquals("Web page", progress.chapterTitle)
    }

    @Test
    fun playWithNothingToReadDoesNotStayPlaying() = runBlocking {
        val empty = chapter("Empty", 1, 0)
        File(empty.fileUri).writeText("")
        val novel = Novel(id = "Empty", title = "Empty", rootTreeUri = tempDir.absolutePath, chapterCount = 1, currentChapterId = empty.id)
        LibraryStateManager.novelsCache = listOf(novel)
        LibraryStateManager.chaptersCache[novel.id] = listOf(empty)
        LibraryStateManager.lastActiveNovelIdCache = novel.id
        LibraryStateManager.lastActiveLoaded = true

        player.play()
        waitUntil("the player to give up") { !player.isPlaying }
        settle()
        assertFalse(progress.isPlaying)
    }
}
