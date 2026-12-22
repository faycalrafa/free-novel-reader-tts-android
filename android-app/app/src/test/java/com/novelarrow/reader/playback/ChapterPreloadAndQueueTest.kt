package com.novelarrow.reader.playback

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.model.SkipWord
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.LibraryStateManager
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.ui.reader.ReaderUiState
import com.novelarrow.reader.ui.reader.delegate.ReaderChapterOperationsDelegate
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowTextToSpeech
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Records what the player queues; the test decides when an utterance starts and ends. */
@Implements(TextToSpeech::class)
class FakeSpeechEngine : ShadowTextToSpeech() {
    @Implementation
    fun setOnUtteranceProgressListener(listener: UtteranceProgressListener?): Int =
        TextToSpeech.SUCCESS.also { callbacks = listener }
    @Implementation
    override fun speak(text: CharSequence?, queueMode: Int, params: Bundle?, utteranceId: String?): Int =
        TextToSpeech.SUCCESS.also { spoken += Spoken(utteranceId.orEmpty(), text.toString(), queueMode) }
    @Implementation
    override fun stop(): Int = TextToSpeech.SUCCESS.also { stops++ }
    @Implementation
    fun isSpeaking(): Boolean = speaking
    @Implementation
    override fun getVoices(): MutableSet<Voice> = super.getVoices().also { voiceCalls++ }
    @Implementation
    override fun setVoice(voice: Voice?): Int = super.setVoice(voice).also { voiceCalls++ }
    @Implementation
    override fun isLanguageAvailable(locale: Locale?): Int = super.isLanguageAvailable(locale).also { voiceCalls++ }

    data class Spoken(val id: String, val text: String, val queueMode: Int)

    companion object {
        var callbacks: UtteranceProgressListener? = null
        val spoken = mutableListOf<Spoken>()
        var stops = 0

        /** Calls about voices and languages, each a slow round trip on a device. */
        var voiceCalls = 0
        var speaking = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [FakeSpeechEngine::class])
class ChapterPreloadAndQueueTest {

    private lateinit var app: Application
    private lateinit var tempDir: File
    private lateinit var repository: LibraryRepository
    private lateinit var settings: SettingsRepository

    private val player get() = AudioPlaybackCoordinator
    private val progress get() = AudioPlaybackCoordinator.playbackProgressState.value
    private val engine get() = FakeSpeechEngine
    private val logs get() = AppLogger.logsState.value.map { it.message }

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        LibraryRepository.clearCacheForTesting()
        tempDir = File(app.cacheDir, "preload_${System.nanoTime()}").apply { mkdirs() }
        player.initialize(app)
        if (engine.callbacks == null) {
            // Another test class may have started the shared player, with an engine that is not this fake.
            val manager = player.javaClass.getDeclaredField("ttsManager").apply { isAccessible = true }.get(player)
            (manager as TtsManager).setEngine(null)
            shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        }
        settings = checkNotNull(player.settingsRepository)
        repository = LibraryRepository(app)
        player.libraryRepository = repository
        player.stop()
        settle()
        runBlocking { repository.getNovels() }
        engine.spoken.clear()
        engine.stops = 0
        engine.speaking = true
        ShadowToast.reset()
    }

    @After
    fun tearDown() {
        player.stop()
        runBlocking { settings.updateSettings { ReaderSettings() } }
        settle()
        LibraryRepository.clearCacheForTesting()
        tempDir.deleteRecursively()
    }

    private fun settle() {
        repeat(10) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20L) }
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000L
        while (!condition()) {
            assertTrue("Timed out waiting for $what, player is at $progress, spoken ${engine.spoken}", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10L)
        }
    }

    private fun text(chapter: Int, paragraph: Int) =
        "Chapter $chapter paragraph $paragraph has easily more than ten words in it for the player."

    private fun store(count: Int, paragraphs: Int = 2): List<Chapter> {
        val chapters = (1..count).map { number ->
            val file = File(tempDir, "$number.txt")
            file.writeText((0 until paragraphs).joinToString("\n\n") { text(number, it) })
            Chapter(id = "${tempDir.name}-$number", novelId = "A", title = "Chapter $number", fileUri = file.absolutePath, orderIndex = number - 1)
        }
        LibraryStateManager.novelsCache = listOf(
            Novel(id = "A", title = "Title A", rootTreeUri = tempDir.absolutePath, chapterCount = count, currentChapterId = chapters[0].id))
        LibraryStateManager.chaptersCache["A"] = chapters
        LibraryStateManager.cacheInitialized = true
        return chapters
    }

    private fun play(chapter: Chapter, paragraph: Int = 0) {
        player.playNovelChapterById("A", chapter.id, paragraph)
        waitUntil("${chapter.title} to play") { progress.chapterId == chapter.id && engine.spoken.isNotEmpty() }
        settle()
    }

    private fun queued(text: String) = engine.spoken.last { it.text == text }
    private fun isQueued(text: String) = engine.spoken.any { it.text == text }

    private fun callback(send: UtteranceProgressListener.() -> Unit) {
        checkNotNull(engine.callbacks).send()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun start(id: String) = callback { onStart(id) }
    private fun end(id: String) = callback { onDone(id) }

    /** Plays the last paragraph of chapter 1 until the first one of chapter 2 is queued behind it. */
    private fun prepareSecondChapter(chapters: List<Chapter>) {
        play(chapters[0], paragraph = 1)
        start(queued(text(1, 1)).id)
        waitUntil("chapter 2 to be queued") { isQueued(text(2, 0)) }
    }

    @Test
    fun startingFirstChapterPreloadsNextOnce() = runBlocking {
        val chapters = store(3)
        play(chapters[0])
        assertFalse("Only the last paragraph may queue the next chapter", isQueued(text(2, 0)))
        val first = ChapterPreloader.getOrLoad(repository, settings.getSettings(), chapters[1])
        prepareSecondChapter(chapters)
        end(queued(text(1, 1)).id)
        start(queued(text(2, 0)).id)
        assertEquals(chapters[1].id, progress.chapterId)
        assertSame(first, ChapterPreloader.getOrLoad(repository, settings.getSettings(), chapters[1]))
    }

    @Test
    fun preparedChapterIsCommittedWithoutStop() {
        val chapters = store(3)
        prepareSecondChapter(chapters)
        assertEquals(TextToSpeech.QUEUE_ADD, queued(text(2, 0)).queueMode)
        val stops = engine.stops
        val spokenBefore = engine.spoken.size
        end(queued(text(1, 1)).id)
        assertEquals(chapters[0].id, progress.chapterId)
        start(queued(text(2, 0)).id)
        assertEquals(chapters[1].id, progress.chapterId)
        assertEquals(1, progress.chapterIndex)
        assertEquals(text(2, 0), progress.currentParagraphText)
        assertTrue(player.isPlaying)
        assertEquals(stops, engine.stops)
        assertEquals(listOf(text(2, 1)), engine.spoken.drop(spokenBefore).map { it.text })
        assertTrue(logs.any { it.startsWith("Chapter gap: ") && it.endsWith("(prepared=true)") })

        end(queued(text(2, 0)).id)
        start(queued(text(2, 1)).id)
        waitUntil("chapter 3 to be queued") { isQueued(text(3, 0)) }
        assertEquals(stops, engine.stops)
        waitUntil("completion of chapter 1") { LibraryStateManager.chaptersCache["A"]?.first()?.isCompleted == true }
    }

    @Test
    fun chapterLoadedDuringLastParagraphIsPreparedThen() {
        val chapters = store(2)
        play(chapters[0], paragraph = 1)
        // An edit makes the loaded chapter outdated, so it is read again after the last paragraph started.
        File(chapters[1].fileUri).writeText(text(2, 7))
        ChapterPreloader.invalidate(chapters[1].id)
        start(queued(text(1, 1)).id)
        assertFalse(isQueued(text(2, 7)))
        waitUntil("the reloaded chapter to be queued") { isQueued(text(2, 7)) }
        assertFalse(isQueued(text(2, 0)))
    }

    @Test
    fun staleCallbacksDoNothing() {
        val chapters = store(3, paragraphs = 4)
        play(chapters[0], paragraph = 1)
        val old = queued(text(1, 1)).id
        player.seekToParagraph(3)
        player.seekToParagraph(1)
        val spoken = engine.spoken.size
        end(old)
        start(old)
        callback { onError(old, -8) }
        assertEquals(1, progress.currentParagraphIndex)
        assertEquals(spoken, engine.spoken.size)
        val current = queued(text(1, 1)).id
        player.pause()
        start(current)
        assertFalse("A late start must not resume a paused player", player.isPlaying)
        assertFalse(progress.isPlaying)
    }

    @Test
    fun seekAndSpeedChangeDropPreparedChapter() {
        val chapters = store(3)
        prepareSecondChapter(chapters)
        val beforeSeek = queued(text(2, 0)).id
        player.seekToParagraph(0)
        start(beforeSeek)
        assertEquals(chapters[0].id, progress.chapterId)
        assertEquals(0, progress.currentParagraphIndex)

        player.seekToParagraph(1)
        start(queued(text(1, 1)).id)
        val beforeSpeed = queued(text(2, 0)).id
        assertFalse(beforeSeek == beforeSpeed)
        player.updateSpeechRate(1.5f)
        start(beforeSpeed)
        assertEquals(chapters[0].id, progress.chapterId)
        assertEquals(text(1, 1), engine.spoken.last().text)
        settle()
    }

    @Test
    fun filterChangeAfterPreparingUsesNormalAdvance() {
        val chapters = store(3)
        prepareSecondChapter(chapters)
        val outdated = queued(text(2, 0)).id
        val stops = engine.stops
        runBlocking { settings.addSkipWord(SkipWord(text = "easily")) }
        end(queued(text(1, 1)).id)
        assertTrue(engine.stops > stops)
        start(outdated)
        assertEquals(chapters[0].id, progress.chapterId)
        waitUntil("chapter 2 by normal advance") { progress.chapterId == chapters[1].id }
        settle()
        val filtered = engine.spoken.last { it.text.startsWith("Chapter 2 paragraph 0") }
        assertFalse(filtered.text.contains("easily"))
        assertEquals(TextToSpeech.QUEUE_FLUSH, filtered.queueMode)
        start(filtered.id)
        assertTrue(logs.any { it.startsWith("Chapter gap: ") && it.endsWith("(prepared=false)") })
    }

    @Test
    fun reorderedChaptersAreNotPlayedFromPreparedOne() {
        val chapters = store(3)
        prepareSecondChapter(chapters)
        end(queued(text(1, 1)).id)
        LibraryStateManager.chaptersCache["A"] = listOf(chapters[0], chapters[2], chapters[1])
        start(queued(text(2, 0)).id)
        waitUntil("chapter 3") { progress.chapterId == chapters[2].id }
    }

    @Test
    fun lastChapterEndsWithPause() {
        val chapters = store(2)
        play(chapters[1], paragraph = 1)
        start(queued(text(2, 1)).id)
        settle()
        end(queued(text(2, 1)).id)
        waitUntil("pause at the end") { !player.isPlaying }
        assertEquals(chapters[1].id, progress.chapterId)
    }

    @Test
    fun emptyChaptersAreSkipped() {
        val chapters = store(4)
        chapters.subList(1, 3).forEach { File(it.fileUri).writeText("") }
        play(chapters[0], paragraph = 1)
        start(queued(text(1, 1)).id)
        settle()
        end(queued(text(1, 1)).id)
        waitUntil("chapter 4 after two empty ones") { isQueued(text(4, 0)) }
        assertEquals(chapters[3].id, progress.chapterId)
        assertTrue(player.isPlaying)
        assertEquals(null, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun fiveEmptyChaptersInARowPause() {
        val chapters = store(8)
        chapters.subList(1, 7).forEach { File(it.fileUri).writeText("") }
        play(chapters[0])
        player.nextChapter()
        waitUntil("pause at an empty chapter") { !player.isPlaying }
        settle()
        assertEquals(chapters[5].id, progress.chapterId)
        assertFalse(progress.isPlaying)
        assertFalse(isQueued(text(8, 0)))
        assertEquals(NO_TEXT, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun emptyChapterPausesWithoutAutoNext() {
        val chapters = store(3)
        File(chapters[1].fileUri).writeText("")
        play(chapters[0])
        player.autoNextChapterEnabled = false
        player.nextChapter()
        waitUntil("pause at the empty chapter") { !player.isPlaying }
        settle()
        assertEquals(chapters[1].id, progress.chapterId)
        assertFalse(isQueued(text(3, 0)))
        assertEquals(NO_TEXT, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun watchdogWaitsForPreparedStartThenAdvances() {
        val chapters = store(3)
        prepareSecondChapter(chapters)
        end(queued(text(1, 1)).id)
        engine.speaking = false
        val spoken = engine.spoken.size
        shadowOf(Looper.getMainLooper()).idleFor(5_500, TimeUnit.MILLISECONDS)
        assertEquals("Nothing may be spoken again before 6 s", spoken, engine.spoken.size)

        shadowOf(Looper.getMainLooper()).idleFor(4_000, TimeUnit.MILLISECONDS)
        waitUntil("chapter 2 by recovery") { progress.chapterId == chapters[1].id }
        assertFalse(engine.spoken.drop(spoken).any { it.text == text(1, 1) })
    }

    @Test
    fun equalTtsSettingsWriteNothing() = runBlocking {
        val shared = settings
        val settings = SettingsRepository(app).also { player.settingsRepository = it }
        settings.setTtsSettings(1.25f, 1.1f, "voice-a")
        val files = checkNotNull(app.filesDir.listFiles()).filter { it.name.endsWith("settings_v1.json") }
        assertEquals(3, files.size)
        files.forEach { it.setLastModified(1_000_000L) }

        player.updateTtsSettings(1.25f, 1.1f, "voice-a")
        settle()
        settings.setTtsSettings(1.25f, 1.1f, "voice-a")
        assertTrue(files.all { it.lastModified() == 1_000_000L })

        settings.setTtsSettings(1.5f, 1.1f, "voice-a")
        assertTrue(files.all { it.lastModified() > 1_000_000L })
        assertEquals(1.5f, settings.getSettings().speechRate, 0f)
        assertEquals("voice-a", settings.getSettings().favoriteVoiceEnglish)
        player.settingsRepository = shared
    }

    @Test
    fun appliedVoiceNeedsNoMoreEngineCalls() {
        val playerCallbacks = engine.callbacks
        ShadowTextToSpeech.addVoice(Voice("voice-b", Locale.US, Voice.QUALITY_HIGH, Voice.LATENCY_LOW, false, emptySet()))
        val manager = TtsManager(app) {}
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        manager.setVoiceByName("voice-b")
        engine.voiceCalls = 0
        repeat(3) {
            manager.setVoiceByName("voice-b")
            manager.speak(it, text(1, it), epoch = 7)
        }
        assertEquals(1, manager.getAvailableVoices().size)
        assertEquals(0, engine.voiceCalls)
        assertEquals(listOf("para_0_7", "para_1_7", "para_2_7"), engine.spoken.map { it.id })

        // Another language was set in between, so the voice is applied again.
        manager.setLanguage(Locale.FRENCH)
        engine.voiceCalls = 0
        manager.speak(3, text(1, 3))
        assertEquals(1, engine.voiceCalls)
        engine.callbacks = playerCallbacks
    }

    @Test
    fun savingChapterInEditorInvalidatesIt() = runBlocking {
        val chapter = store(1).first()
        val scope = CoroutineScope(Dispatchers.Main)
        val before = ChapterPreloader.getOrLoad(repository, settings.getSettings(), chapter)
        var reloaded = false
        val state = MutableStateFlow(ReaderUiState(currentChapter = chapter))
        val editor = ReaderChapterOperationsDelegate(
            scope, state, repository,
            loadChapterContent = { _, _ -> reloaded = true },
            speakAtParagraph = {}, updatePlaybackServiceNotification = {}, onRefreshLibrary = {}
        )
        val edits = ChapterPreloader.editCount
        editor.openRawChapterEditor()
        waitUntil("the editor to open") { state.value.showRawEditor }
        editor.saveRawChapterContent(text(1, 9))
        waitUntil("the edited chapter to reload") { reloaded }
        scope.cancel()
        assertEquals(edits + 1, ChapterPreloader.editCount)
        val after = ChapterPreloader.getOrLoad(repository, settings.getSettings(), chapter)
        assertNotSame(before, after)
        assertEquals(listOf(text(1, 9)), after.paragraphs.map { it.spokenText })
    }

    @Test
    fun editorSavesToTheChapterItOpened() {
        val chapters = store(2)
        val scope = CoroutineScope(Dispatchers.Main)
        val state = MutableStateFlow(ReaderUiState(currentChapter = chapters[0]))
        val reloaded = mutableListOf<String>()
        val editor = ReaderChapterOperationsDelegate(
            scope, state, repository,
            loadChapterContent = { chapter, _ -> reloaded += chapter.id },
            speakAtParagraph = {}, updatePlaybackServiceNotification = {}, onRefreshLibrary = {}
        )
        val second = File(chapters[1].fileUri).readText()
        editor.openRawChapterEditor()
        waitUntil("the editor to open") { state.value.showRawEditor }
        state.update { it.copy(currentChapter = chapters[1]) }
        editor.saveRawChapterContent(text(1, 9))
        waitUntil("the editor to close") { !state.value.showRawEditor }
        settle()
        scope.cancel()
        assertEquals(text(1, 9), File(chapters[0].fileUri).readText())
        assertEquals(second, File(chapters[1].fileUri).readText())
        assertEquals("The shown chapter was not edited", emptyList<String>(), reloaded)
    }

    @Test
    fun pauseWritesFolderProgressAtOnce() {
        val chapters = store(2)
        play(chapters[0], paragraph = 1)
        val file = File(tempDir, ".progress.json")
        file.delete()
        player.pause()
        waitUntil(".progress.json") { file.exists() && file.readText().contains(chapters[0].id) }
    }

    private companion object {
        const val NO_TEXT = "This chapter has no readable text"
    }
}
