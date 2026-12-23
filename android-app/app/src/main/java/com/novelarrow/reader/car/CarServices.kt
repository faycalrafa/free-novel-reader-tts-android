package com.novelarrow.reader.car

import android.app.Application
import com.novelarrow.reader.data.export.AudioFileItem
import com.novelarrow.reader.data.export.AudioLibraryContent
import com.novelarrow.reader.data.export.AudioLibraryScanner
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.ui.browser.BrowserSession
import com.novelarrow.reader.ui.browser.BrowserViewModel
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the car pages show and do: the same player, library, settings and browser as the phone's. */
class CarServices(private val application: Application, private val scope: CoroutineScope) {

    private val player = AudioPlaybackCoordinator
    private val library = LibraryRepository(application)
    private val settingsRepository = SettingsRepository(application)

    val progress: StateFlow<PlaybackProgress> get() = player.playbackProgressState
    val paragraphs: StateFlow<List<Paragraph>> get() = player.currentParagraphsState
    val settings: StateFlow<ReaderSettings> get() = settingsRepository.settingsFlow
    val speechRate: StateFlow<Float> get() = player.currentSpeechRateState
    val sleepTimerMinutes: StateFlow<Int> get() = player.sleepTimerMinutesState
    val sleepTimerSeconds: StateFlow<Int> get() = player.sleepTimerRemainingSecondsState

    /** Made on first use: a car that never opens a web page costs no browser. */
    val browser: BrowserViewModel by lazy { BrowserSession.viewModel(application) }

    /** The car can start the app by itself, so the player may hold nothing yet. */
    fun start() {
        player.initialize(application)
        BrowserSession.retain(this)
        if (progress.value.source == PlaybackSource.NONE) player.restoreLastHearingSession(autoPlay = false)
    }

    fun stop() = BrowserSession.release(this)

    fun togglePlayPause() = player.togglePlayPause()
    fun nextChapter() = player.nextChapter()
    fun previousChapter() = player.previousChapter()
    fun nextParagraph() = player.nextParagraph()
    fun previousParagraph() = player.previousParagraph()
    fun cycleSpeed() = player.cycleSpeechRate()
    fun cycleSleepTimer() = player.cycleSleepTimer()

    fun readFrom(index: Int) {
        if (progress.value.source == PlaybackSource.BROWSER) return browser.seekToParagraph(index)
        player.seekToParagraph(index)
        if (!player.isPlaying) player.play()
    }

    fun seekToFraction(fraction: Float) {
        val now = progress.value
        if (now.source == PlaybackSource.AUDIO_FILE) {
            player.seekAudioFile((now.audioFileDurationMs * fraction).toLong())
        } else if (now.totalParagraphs > 0) {
            player.seekToParagraph((now.totalParagraphs * fraction).toInt().coerceIn(0, now.totalParagraphs - 1))
        }
    }

    fun cycleTextSize() {
        val next = TEXT_SIZES.firstOrNull { it > settings.value.carTextSizeSp } ?: TEXT_SIZES.first()
        scope.launch { settingsRepository.setCarTextSize(next) }
    }

    /** Last read first. */
    suspend fun novels(): List<Novel> = library.getNovels().sortedByDescending { it.lastUpdated }

    suspend fun chapters(novelId: String): List<Chapter> = library.getChapters(novelId)

    suspend fun audio(): AudioLibraryContent = withContext(Dispatchers.IO) {
        try {
            AudioLibraryScanner.scan(application)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Audio files cannot be listed: ${e.message}", e)
            AudioLibraryContent()
        }
    }

    /** Without [chapterId], goes on where the novel was left. */
    fun playNovel(novelId: String, chapterId: String? = null) = player.playNovelChapterById(novelId, chapterId)

    fun playAudio(files: List<AudioFileItem>, index: Int) = player.playAudioFile(files[index].file, files.map { it.file }, index)

    private companion object {
        const val TAG = "CarServices"
        val TEXT_SIZES = listOf(20f, 24f, 28f, 34f)
    }
}
