package com.novelarrow.reader.playback

import android.content.Context
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.parser.ChapterParser
import com.novelarrow.reader.data.repository.BackgroundPersistenceQueue
import com.novelarrow.reader.data.repository.BrowserPlaybackSessionManager
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

internal class CoordinatorPlaybackNavigator(
    private val scope: CoroutineScope,
    private val contextProvider: () -> Context?,
    private val libraryRepositoryProvider: () -> LibraryRepository?,
    private val settingsRepositoryProvider: () -> SettingsRepository?,
    private val voiceEngine: CoordinatorVoiceEngine,
    private val audioFileDelegate: CoordinatorAudioFileDelegate,
    private val isPlayingFlow: MutableStateFlow<Boolean>,
    private val playbackProgressFlow: MutableStateFlow<PlaybackProgress>,
    private val currentInfoFlow: MutableStateFlow<String>,
    private val onSpeakParagraph: () -> Unit,
    private val onFollowingChapterLoaded: () -> Unit,
    private val onPause: () -> Unit,
    private val updateServiceState: () -> Unit,
    private val ensureServiceRunning: (Context) -> Unit,
    private val startSleepTimerIfConfigured: () -> Unit
) {

    private val TAG = "CoordinatorPlaybackNavigator"

    var currentSource: PlaybackSource = PlaybackSource.NONE
    var currentNovelId: String? = null
    var currentNovelTitle: String = "BookReader"
    var currentChapterId: String? = null
    var currentChapterTitle: String = ""
    var currentChapterIndex: Int = 0
    var totalChaptersCount: Int = 0
    val paragraphsFlow = MutableStateFlow<List<Paragraph>>(emptyList())
    var currentParagraphs: List<Paragraph> by paragraphsFlow::value
    var currentParagraphIndex: Int = 0
    var totalParagraphsCount: Int = 0
    var progressText: () -> String = { AppText.get(R.string.playback_ready) }
    val currentProgressText: String get() = progressText()

    var autoNextChapterEnabled: Boolean = true
    var autoNextOnFinishedPage: Boolean = true
    var browserNextChapterCallback: (() -> Unit)? = null
    var browserPrevChapterCallback: (() -> Unit)? = null

    var lastActiveSource: PlaybackSource = PlaybackSource.NONE
    var lastActiveBrowserChapterTitle: String = ""
    var lastActiveBrowserParagraphs: List<Paragraph> = emptyList()
    var lastActiveBrowserParagraphIndex: Int = 0

    private val transition = ChapterTransitionController(
        scope = scope,
        libraryRepositoryProvider = libraryRepositoryProvider,
        settingsRepositoryProvider = settingsRepositoryProvider,
        playingChapterProvider = {
            currentNovelId?.let { PlayingChapter(it, currentNovelTitle, currentChapterId, currentChapterIndex) }
        },
        onChapterReady = ::playLoadedChapter,
        onFollowingLoaded = onFollowingChapterLoaded,
        onPlaybackEnded = onPause
    )

    private val sessionCounter = AtomicInteger()

    /** Ticket of the session load that starts playing when it finishes, 0 when there is none. */
    private val autoPlayTicket = AtomicInteger()

    /** Every entry point that replaces what the player holds calls this first, so older loads are dropped. */
    fun beginSession(autoPlayWhenLoaded: Boolean = false): Int {
        transition.cancel()
        val ticket = sessionCounter.incrementAndGet()
        autoPlayTicket.set(if (autoPlayWhenLoaded) ticket else 0)
        return ticket
    }

    fun isCurrentSession(ticket: Int): Boolean = sessionCounter.get() == ticket

    /** True once, when the load of [ticket] must start playing and no pause came in between. */
    fun takeAutoPlay(ticket: Int): Boolean = autoPlayTicket.compareAndSet(ticket, 0)

    /** The session of [ticket] has nothing to read: a play that waited for it must not look like it is playing. */
    fun abandonAutoPlay(ticket: Int) {
        if (takeAutoPlay(ticket) && isCurrentSession(ticket) && isPlayingFlow.value) onPause()
    }

    /** A pause stops a running chapter change but keeps its target for [resumeTransition]. */
    fun interruptTransition() {
        autoPlayTicket.set(0)
        transition.cancel(keepTarget = true)
    }

    val isChangingChapter: Boolean get() = transition.isRunning
    fun followingChapter(): LoadedChapter? = transition.followingChapter()
    fun resumeTransition(): Boolean = transition.resume()
    fun hasInterruptedTransition(novelId: String?): Boolean = novelId == currentNovelId && transition.isInterrupted

    private fun neighborText(paras: List<Paragraph>, idx: Int): Pair<String, String> =
        (paras.getOrNull(idx - 1)?.spokenText ?: "") to (paras.getOrNull(idx + 1)?.spokenText ?: "")

    fun playReaderChapter(
        context: Context,
        novelId: String,
        novelTitle: String,
        chapterId: String,
        chapterTitle: String,
        chapterIndex: Int,
        totalChapters: Int,
        paragraphs: List<Paragraph>,
        startParagraphIndex: Int,
        autoNext: Boolean = true,
        rate: Float = voiceEngine.currentSpeechRate,
        pitch: Float = voiceEngine.currentSpeechPitch,
        voiceName: String? = voiceEngine.currentVoiceName,
        isPreMerged: Boolean = false
    ) {
        val effectiveParas = if (!isPreMerged && paragraphs.isNotEmpty()) {
            ChapterParser.mergeShortParagraphs(paragraphs, minWordThreshold = 10)
        } else paragraphs

        beginSession()
        if (currentChapterId != chapterId) BackgroundPersistenceQueue.requestFlush()
        autoNextChapterEnabled = autoNext
        BrowserPlaybackSessionManager.setLastPlaybackSource(context, BrowserPlaybackSessionManager.SOURCE_READER)
        applyReaderSession(
            novelId, novelTitle, chapterId, chapterTitle, chapterIndex, totalChapters,
            effectiveParas, startParagraphIndex, isPlaying = true
        )
        isPlayingFlow.value = true

        voiceEngine.updateTtsSettings(rate, pitch, voiceName)
        ensureServiceRunning(context)
        updateServiceState()
        startSleepTimerIfConfigured()
        onSpeakParagraph()
    }

    /** Makes this chapter the player's session, without touching speech or [isPlayingFlow]. */
    fun applyReaderSession(
        novelId: String,
        novelTitle: String,
        chapterId: String,
        chapterTitle: String,
        chapterIndex: Int,
        totalChapters: Int,
        paragraphs: List<Paragraph>,
        paragraphIndex: Int,
        isPlaying: Boolean
    ) {
        val index = paragraphIndex.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
        currentSource = PlaybackSource.READER
        lastActiveSource = PlaybackSource.READER
        currentNovelId = novelId
        currentNovelTitle = novelTitle
        currentChapterId = chapterId
        currentChapterTitle = chapterTitle
        currentChapterIndex = chapterIndex
        totalChaptersCount = totalChapters
        currentParagraphs = paragraphs
        totalParagraphsCount = paragraphs.size
        currentParagraphIndex = index
        progressText = PositionText.chapter(chapterIndex, totalChapters, index, paragraphs.size)

        val (prevText, nextText) = neighborText(paragraphs, index)
        playbackProgressFlow.update {
            it.copy(
                isPlaying = isPlaying, source = PlaybackSource.READER,
                novelId = novelId, novelTitle = novelTitle,
                chapterId = chapterId, chapterTitle = chapterTitle,
                chapterIndex = chapterIndex, totalChapters = totalChapters,
                currentParagraphIndex = index, totalParagraphs = paragraphs.size,
                currentParagraphText = paragraphs.getOrNull(index)?.spokenText ?: "",
                previousParagraphText = prevText, nextParagraphText = nextText
            )
        }
    }

    /** See [AudioPlaybackCoordinator.onReaderChapterOpened]. */
    fun onReaderChapterOpened(
        novelId: String,
        novelTitle: String,
        chapterId: String,
        chapterTitle: String,
        chapterIndex: Int,
        totalChapters: Int,
        paragraphs: List<Paragraph>,
        paragraphIndex: Int
    ) {
        if (isPlayingFlow.value || transition.isRunning || autoPlayTicket.get() != 0) return
        if (currentSource == PlaybackSource.BROWSER || currentSource == PlaybackSource.AUDIO_FILE) return
        beginSession()
        applyReaderSession(
            novelId, novelTitle, chapterId, chapterTitle, chapterIndex, totalChapters,
            paragraphs, paragraphIndex, isPlaying = false
        )
        updateServiceState()
    }

    private fun playLoadedChapter(loaded: LoadedChapter) {
        val context = contextProvider() ?: return AppLogger.w(TAG, "Cannot play chapter ${loaded.chapter.title}: no context")
        playReaderChapter(
            context = context,
            novelId = loaded.novelId,
            novelTitle = loaded.novelTitle,
            chapterId = loaded.chapter.id,
            chapterTitle = loaded.chapter.displayTitle,
            chapterIndex = loaded.chapterIndex,
            totalChapters = loaded.totalChapters,
            paragraphs = loaded.paragraphs,
            startParagraphIndex = 0,
            autoNext = autoNextChapterEnabled,
            isPreMerged = true
        )
    }

    /** The next chapter already speaks, right behind the last paragraph: only the session moves on. */
    fun onPreparedChapterStarted(loaded: LoadedChapter, paragraphIndex: Int) {
        applyReaderSession(
            loaded.novelId, loaded.novelTitle, loaded.chapter.id, loaded.chapter.displayTitle, loaded.chapterIndex,
            loaded.totalChapters, loaded.paragraphs, paragraphIndex, isPlaying = true
        )
        updateServiceState()
        followingChapter()
    }

    fun playBrowserParagraphs(
        context: Context,
        chapterTitle: String,
        paragraphs: List<Paragraph>,
        startParagraphIndex: Int,
        rate: Float = voiceEngine.currentSpeechRate,
        pitch: Float = voiceEngine.currentSpeechPitch,
        voiceName: String? = voiceEngine.currentVoiceName,
        isPreMerged: Boolean = false
    ) {
        val effectiveParas = if (!isPreMerged && paragraphs.isNotEmpty()) {
            ChapterParser.mergeShortParagraphs(paragraphs, minWordThreshold = 10)
        } else paragraphs

        beginSession()
        currentSource = PlaybackSource.BROWSER
        lastActiveSource = PlaybackSource.BROWSER
        BrowserPlaybackSessionManager.setLastPlaybackSource(context, BrowserPlaybackSessionManager.SOURCE_BROWSER)
        currentNovelId = null
        currentNovelTitle = AppText.get(R.string.playback_web_reading)
        currentChapterId = null
        currentChapterTitle = chapterTitle
        currentChapterIndex = 0
        totalChaptersCount = 1
        currentParagraphs = effectiveParas
        totalParagraphsCount = effectiveParas.size

        val clampedStart = startParagraphIndex.coerceIn(0, (effectiveParas.size - 1).coerceAtLeast(0))
        currentParagraphIndex = clampedStart
        lastActiveBrowserChapterTitle = chapterTitle
        lastActiveBrowserParagraphs = effectiveParas
        lastActiveBrowserParagraphIndex = clampedStart

        progressText = PositionText.paragraph(clampedStart, effectiveParas.size)

        val (prevText, nextText) = neighborText(effectiveParas, clampedStart)
        playbackProgressFlow.update {
            it.copy(
                isPlaying = true, source = PlaybackSource.BROWSER,
                novelId = null, novelTitle = currentNovelTitle,
                chapterId = null, chapterTitle = chapterTitle,
                chapterIndex = 0, totalChapters = 1,
                currentParagraphIndex = clampedStart, totalParagraphs = effectiveParas.size,
                currentParagraphText = effectiveParas.getOrNull(clampedStart)?.spokenText ?: "",
                previousParagraphText = prevText, nextParagraphText = nextText
            )
        }
        isPlayingFlow.value = true

        voiceEngine.updateTtsSettings(rate, pitch, voiceName)
        ensureServiceRunning(context)
        updateServiceState()
        startSleepTimerIfConfigured()
        onSpeakParagraph()
    }

    fun updateActiveParagraphs(newParas: List<Paragraph>, isPreMerged: Boolean = false) {
        val effective = if (!isPreMerged && newParas.isNotEmpty()) {
            ChapterParser.mergeShortParagraphs(newParas, minWordThreshold = 10)
        } else newParas
        currentParagraphs = effective
        totalParagraphsCount = effective.size
        currentParagraphIndex = currentParagraphIndex.coerceIn(0, (effective.size - 1).coerceAtLeast(0))
        val (prevText, nextText) = neighborText(effective, currentParagraphIndex)
        playbackProgressFlow.update {
            it.copy(
                totalParagraphs = effective.size,
                currentParagraphIndex = currentParagraphIndex,
                currentParagraphText = effective.getOrNull(currentParagraphIndex)?.spokenText ?: "",
                previousParagraphText = prevText, nextParagraphText = nextText
            )
        }
        updateServiceState()
    }

    /** Stores the position and writes it to the novel folder at once, because playback stops here. */
    fun saveCurrentReaderProgress() {
        val novelId = currentNovelId
        if (currentSource == PlaybackSource.READER && novelId != null) {
            val isCompleted = totalParagraphsCount > 0 && currentParagraphIndex >= totalParagraphsCount - 1
            storeProgress(novelId, currentChapterIndex, currentParagraphIndex, isCompleted, currentChapterId, flush = true)
        } else {
            BackgroundPersistenceQueue.requestFlush()
        }
    }

    fun restoreLastHearingSession(autoPlay: Boolean = false, callback: (() -> Unit)? = null) {
        CoordinatorSessionRestorer.restoreLastHearingSession(
            scope = scope,
            navigator = this,
            contextProvider = contextProvider,
            libraryRepositoryProvider = libraryRepositoryProvider,
            settingsRepositoryProvider = settingsRepositoryProvider,
            isPlayingFlow = isPlayingFlow,
            playbackProgressFlow = playbackProgressFlow,
            onSpeakParagraph = onSpeakParagraph,
            updateServiceState = updateServiceState,
            ensureServiceRunning = ensureServiceRunning,
            autoPlay = autoPlay,
            callback = callback
        )
    }

    fun playNovelChapterById(novelId: String, chapterId: String? = null, startParagraphIndex: Int? = null, autoPlay: Boolean = true, onComplete: ((Boolean) -> Unit)? = null) =
        CoordinatorSessionRestorer.playNovelChapterById(scope, this, contextProvider, libraryRepositoryProvider, settingsRepositoryProvider, updateServiceState, ensureServiceRunning, novelId, chapterId, startParagraphIndex, autoPlay, onComplete)

    /** The chapter ended by itself or was stepped past its edge. A change that is already loading wins. */
    fun advancePastChapterEdge(direction: Int) {
        if (!transition.isRunning) transition.request(direction)
    }

    /** Moving inside the loaded chapter gives up a chapter change that a pause left waiting. */
    private fun dropInterruptedTransition() {
        if (!transition.isRunning) transition.cancel()
    }

    private fun updateProgressTextAndService(paraIdx: Int) {
        progressText = if (currentSource == PlaybackSource.READER && totalChaptersCount > 0) {
            PositionText.chapter(currentChapterIndex, totalChaptersCount, paraIdx, totalParagraphsCount)
        } else {
            PositionText.paragraph(paraIdx, totalParagraphsCount)
        }
        updateServiceState()
    }

    private fun moveToParagraph(index: Int) {
        currentParagraphIndex = index
        val (prevText, nextText) = neighborText(currentParagraphs, index)
        playbackProgressFlow.update {
            it.copy(currentParagraphIndex = index, currentParagraphText = currentParagraphs.getOrNull(index)?.spokenText ?: "", previousParagraphText = prevText, nextParagraphText = nextText)
        }
        updateProgressTextAndService(index)
    }

    fun nextParagraph() {
        if (currentSource == PlaybackSource.AUDIO_FILE) {
            audioFileDelegate.onAudioFileCompleted()
            return
        }
        dropInterruptedTransition()
        val next = currentParagraphIndex + 1
        if (next < currentParagraphs.size) {
            moveToParagraph(next)
            onSpeakParagraph()
        } else {
            if (currentSource == PlaybackSource.READER) advancePastChapterEdge(1)
            else triggerSiteNextChapter()
        }
    }

    fun previousParagraph() {
        if (currentSource == PlaybackSource.AUDIO_FILE) {
            val list = audioFileDelegate.currentPlaylist
            val cur = audioFileDelegate.currentAudioFile
            val idx = list.indexOfFirst { it.canonicalPath == cur?.canonicalPath }
            if (idx > 0) {
                audioFileDelegate.playAudioFile(list[idx - 1], list, idx - 1)
            }
            return
        }
        dropInterruptedTransition()
        val prev = currentParagraphIndex - 1
        if (prev >= 0) {
            moveToParagraph(prev)
            onSpeakParagraph()
        } else {
            if (currentSource == PlaybackSource.READER) advancePastChapterEdge(-1)
            else triggerSitePrevChapter()
        }
    }

    fun seekToParagraph(targetPara: Int) {
        if (currentSource == PlaybackSource.AUDIO_FILE) {
            val list = audioFileDelegate.currentPlaylist
            if (targetPara in list.indices) {
                audioFileDelegate.playAudioFile(list[targetPara], list, targetPara)
            }
            return
        }
        if (currentParagraphs.isEmpty()) return
        dropInterruptedTransition()
        val target = targetPara.coerceIn(0, currentParagraphs.size - 1)
        moveToParagraph(target)
        if (isPlayingFlow.value) {
            onSpeakParagraph()
        }
    }

    fun nextChapter() {
        if (currentSource == PlaybackSource.AUDIO_FILE) {
            audioFileDelegate.onAudioFileCompleted()
        } else if (currentSource == PlaybackSource.READER) {
            transition.request(1)
        } else {
            triggerSiteNextChapter()
        }
    }

    fun previousChapter() {
        if (currentSource == PlaybackSource.AUDIO_FILE) {
            previousParagraph()
        } else if (currentSource == PlaybackSource.READER) {
            transition.request(-1)
        } else {
            triggerSitePrevChapter()
        }
    }

    fun skipParagraphs(offset: Int) {
        if (currentParagraphs.isEmpty()) return
        val target = (currentParagraphIndex + offset).coerceIn(0, currentParagraphs.size - 1)
        seekToParagraph(target)
    }

    fun triggerSiteNextChapter() {
        browserNextChapterCallback?.invoke()
    }

    fun triggerSitePrevChapter() {
        browserPrevChapterCallback?.invoke()
    }

    fun onParagraphChanged(idx: Int, para: Paragraph?) {
        currentParagraphIndex = idx
        if (currentSource == PlaybackSource.BROWSER) {
            lastActiveBrowserParagraphIndex = idx
        }
        isPlayingFlow.value = true
        val (prevText, nextText) = neighborText(currentParagraphs, idx)
        playbackProgressFlow.update {
            it.copy(isPlaying = true, currentParagraphIndex = idx, currentParagraphText = para?.spokenText ?: "", previousParagraphText = prevText, nextParagraphText = nextText)
        }
        updateProgressTextAndService(idx)
    }

    fun saveChapterProgress(novelId: String, chapIdx: Int, paraIdx: Int, isCompleted: Boolean) {
        val chapId = currentChapterId.takeIf { currentNovelId == novelId && currentChapterIndex == chapIdx }
        // A completed chapter is followed by a chapter change, which must not wait for the write interval.
        storeProgress(novelId, chapIdx, paraIdx, isCompleted, chapId, flush = isCompleted)
    }

    private fun storeProgress(novelId: String, chapIdx: Int, paraIdx: Int, isCompleted: Boolean, chapId: String?, flush: Boolean) {
        scope.launch(Dispatchers.IO) {
            try {
                libraryRepositoryProvider()?.updateChapterProgress(
                    novelId = novelId,
                    chapterIndex = chapIdx,
                    paragraphIndex = paraIdx,
                    scrollOffset = 0,
                    isCompleted = isCompleted,
                    chapterId = chapId
                )
                if (flush) BackgroundPersistenceQueue.requestFlush()
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed saving chapter progress: ${e.message}", e)
            }
        }
    }
}
