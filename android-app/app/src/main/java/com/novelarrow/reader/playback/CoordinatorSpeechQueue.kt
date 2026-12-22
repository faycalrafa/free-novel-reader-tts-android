package com.novelarrow.reader.playback

import android.os.SystemClock
import android.speech.tts.TextToSpeech
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Feeds paragraphs to the speech engine, one ahead of the spoken one, and puts the first paragraph of the
 * next chapter behind the last one so that chapters follow each other without a gap.
 *
 * Every filling of the engine's queue has an epoch. A flush starts a new one, so callbacks of flushed
 * paragraphs are recognised and ignored. All state is used on Main only.
 */
internal class CoordinatorSpeechQueue(
    private val scope: CoroutineScope,
    private val ttsManagerProvider: () -> TtsManager?,
    private val settingsRepositoryProvider: () -> SettingsRepository?,
    private val voiceEngine: CoordinatorVoiceEngine,
    private val paragraphsProvider: () -> List<Paragraph>,
    private val currentParagraphIndexProvider: () -> Int,
    private val isPlayingProvider: () -> Boolean,
    private val currentSourceProvider: () -> PlaybackSource,
    private val autoNextChapterProvider: () -> Boolean,
    private val autoNextBrowserPageProvider: () -> Boolean,
    private val currentNovelIdProvider: () -> String?,
    private val currentChapterIdProvider: () -> String?,
    private val currentChapterIndexProvider: () -> Int,
    private val isChangingChapterProvider: () -> Boolean,
    /** The chapter after the playing one if it is loaded and still right, else null; then it starts loading it. */
    private val followingChapterProvider: () -> LoadedChapter?,
    private val onPreparedChapterStarted: (chapter: LoadedChapter, paragraphIndex: Int) -> Unit,
    private val onParagraphChanged: (index: Int, paragraph: Paragraph?) -> Unit,
    private val onChapterAdvanceNeeded: () -> Unit,
    private val onBrowserNextPageNeeded: () -> Unit,
    private val onPauseRequested: () -> Unit,
    private val onProgressSaveRequested: (novelId: String, chapIdx: Int, paraIdx: Int, isCompleted: Boolean) -> Unit,
    private val showToast: (String) -> Unit
) {

    /** The next chapter, whose first readable paragraph already waits in the engine's queue. */
    private class PreparedChapter(val epoch: Int, val chapter: LoadedChapter, val paragraphIndex: Int)

    private var epochCounter = 0
    private var currentEpoch = 0
    private var prepared: PreparedChapter? = null

    /** True from the end of the last paragraph until the prepared chapter starts to speak. */
    private var isAwaitingPreparedStart = false
    private var isSpeakingLastParagraph = false
    private var lastEnqueuedParagraphIndex = -1
    private var lastProgressTimestamp = SystemClock.elapsedRealtime()
    private var consecutiveErrorCount = 0

    /** Chapters without readable text since the last spoken paragraph. */
    private var emptyChapterCount = 0
    private var ttsWatchdogJob: Job? = null

    /** Chapter that ended last and when, until the next chapter starts. Only for the gap log. */
    private var endedChapter: Pair<String?, Long>? = null

    /** Forgets everything queued, for a pause. The caller stops the engine. */
    fun reset() {
        startEpoch()
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = null
        endedChapter = null
        emptyChapterCount = 0
    }

    private fun startEpoch() {
        currentEpoch = ++epochCounter
        prepared = null
        isAwaitingPreparedStart = false
        isSpeakingLastParagraph = false
        lastEnqueuedParagraphIndex = -1
    }

    /** Empties the engine's queue. The new epoch comes first, so the engine's answers to it are ignored. */
    private fun flush() {
        startEpoch()
        ttsManagerProvider()?.stop()
    }

    private fun startWatchdog() {
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = scope.launch(Dispatchers.Main) {
            while (isPlayingProvider() && (currentSourceProvider() == PlaybackSource.READER || currentSourceProvider() == PlaybackSource.BROWSER)) {
                delay(WATCHDOG_INTERVAL_MS)
                if (!isPlayingProvider()) break
                recoverFromStall()
            }
        }
    }

    private fun recoverFromStall() {
        val now = SystemClock.elapsedRealtime()
        val isChangingChapter = isAwaitingPreparedStart || isChangingChapterProvider()
        val limit = if (isChangingChapter) CHAPTER_CHANGE_LIMIT_MS else STALL_LIMIT_MS
        if (now - lastProgressTimestamp < limit || paragraphsProvider().isEmpty()) return
        if (ttsManagerProvider()?.isSpeaking() == true) return

        AppLogger.w(TAG, "Watchdog detected TTS stall at paragraph ${currentParagraphIndexProvider()}. Auto-recovering...")
        lastProgressTimestamp = now
        if (isAwaitingPreparedStart) {
            flush()
            onChapterAdvanceNeeded()
        } else {
            speakCurrentParagraph()
        }
    }

    private fun nextReadable(from: Int): Int? {
        val paras = paragraphsProvider()
        return (from.coerceAtLeast(0) until paras.size).firstOrNull { paras[it].spokenText.isNotBlank() }
    }

    private fun enqueueParagraph(idx: Int, queueMode: Int) {
        val paragraph = paragraphsProvider().getOrNull(idx) ?: return
        speak(paragraph, idx, currentEpoch, queueMode)
        lastEnqueuedParagraphIndex = maxOf(lastEnqueuedParagraphIndex, idx)
    }

    private fun speak(paragraph: Paragraph, index: Int, epoch: Int, queueMode: Int) {
        val spoken = paragraph.spokenText.trim()
        val settings = settingsRepositoryProvider()?.getSettings()
        val voiceForLang = when (LanguageDetectionEngine.detectLanguage(spoken)) {
            SupportedLanguage.ARABIC -> settings?.favoriteVoiceArabic ?: voiceEngine.currentVoiceName
            SupportedLanguage.FRENCH -> settings?.favoriteVoiceFrench ?: voiceEngine.currentVoiceName
            SupportedLanguage.ENGLISH -> voiceEngine.currentVoiceName ?: settings?.favoriteVoiceEnglish
        }
        val tts = ttsManagerProvider() ?: return
        tts.setVoiceByName(voiceForLang ?: voiceEngine.currentVoiceName)
        tts.speak(
            index = index,
            text = spoken,
            rate = voiceEngine.currentSpeechRate,
            pitch = voiceEngine.currentSpeechPitch,
            queueMode = queueMode,
            epoch = epoch
        )
    }

    fun speakCurrentParagraph() {
        val paras = paragraphsProvider()
        if (currentSourceProvider() == PlaybackSource.READER && nextReadable(0) == null) {
            skipEmptyChapter()
            return
        }
        var idx = currentParagraphIndexProvider()
        if (idx !in paras.indices) return

        // If current paragraph has blank spoken text, skip forward to next readable paragraph
        if (paras[idx].spokenText.isBlank()) {
            val readable = nextReadable(idx)
            if (readable == null) {
                advance()
                return
            }
            idx = readable
            onParagraphChanged(idx, paras.getOrNull(idx))
        }

        flush()
        emptyChapterCount = 0
        lastProgressTimestamp = SystemClock.elapsedRealtime()
        enqueueParagraph(idx, TextToSpeech.QUEUE_FLUSH)
        nextReadable(idx + 1)?.let { enqueueParagraph(it, TextToSpeech.QUEUE_ADD) }
        startWatchdog()

        // Whatever started this speech, the next chapter must be loaded long before this one ends.
        if (currentSourceProvider() == PlaybackSource.READER) followingChapterProvider()
    }

    /** Goes on to the next chapter when this one has nothing to read, and gives up after several in a row. */
    private fun skipEmptyChapter() {
        if (isChangingChapterProvider()) return
        flush()
        emptyChapterCount++
        AppLogger.w(TAG, "Chapter ${currentChapterIdProvider()} has no readable text ($emptyChapterCount in a row)")
        if (autoNextChapterProvider() && emptyChapterCount < MAX_EMPTY_CHAPTERS) {
            onChapterAdvanceNeeded()
        } else {
            showToast("This chapter has no readable text")
            onPauseRequested()
        }
    }

    /** Goes on after the last paragraph the slow way: the next chapter is loaded, then spoken. */
    private fun advance() {
        if (currentSourceProvider() == PlaybackSource.READER && autoNextChapterProvider()) {
            onChapterAdvanceNeeded()
        } else if (currentSourceProvider() == PlaybackSource.BROWSER && autoNextBrowserPageProvider()) {
            AppLogger.i(TAG, "Browser playback finished last paragraph, advancing to next page")
            onBrowserNextPageNeeded()
        } else {
            onPauseRequested()
        }
    }

    /** Queues the next chapter's first paragraph once the last paragraph speaks and that chapter is loaded. */
    fun prepareNextChapter() {
        if (!isSpeakingLastParagraph || prepared != null || !isPlayingProvider()) return
        if (currentSourceProvider() != PlaybackSource.READER || !autoNextChapterProvider() || isChangingChapterProvider()) return
        val chapter = followingChapterProvider() ?: return
        val first = chapter.paragraphs.indexOfFirst { it.spokenText.isNotBlank() }
        if (first < 0) return
        val next = PreparedChapter(++epochCounter, chapter, first)
        prepared = next
        speak(chapter.paragraphs[first], first, next.epoch, TextToSpeech.QUEUE_ADD)
    }

    /** The prepared chapter as the library has it now; null when it must not be played any more. */
    private fun confirm(prepared: PreparedChapter): LoadedChapter? {
        if (!isPlayingProvider() || !autoNextChapterProvider() || isChangingChapterProvider()) return null
        return followingChapterProvider()?.takeIf { it.paragraphs === prepared.chapter.paragraphs }
    }

    /** Makes the prepared chapter, which already speaks, the current one. False when it had to be stopped. */
    private fun commitPreparedChapter(next: PreparedChapter, at: Long): Boolean {
        val chapter = confirm(next)
        if (chapter == null) {
            AppLogger.i(TAG, "Prepared chapter ${next.chapter.chapter.title} is outdated, changing chapter normally")
            flush()
            advance()
            return false
        }
        prepared = null
        isAwaitingPreparedStart = false
        currentEpoch = next.epoch
        lastEnqueuedParagraphIndex = next.paragraphIndex
        onPreparedChapterStarted(chapter, next.paragraphIndex)
        logChapterGap(at, wasPrepared = true)
        nextReadable(next.paragraphIndex + 1)?.let { enqueueParagraph(it, TextToSpeech.QUEUE_ADD) }
        return true
    }

    private fun logChapterGap(at: Long, wasPrepared: Boolean) {
        val (chapterId, endedAt) = endedChapter ?: return
        endedChapter = null
        if (chapterId != currentChapterIdProvider()) {
            AppLogger.i(TAG, "Chapter gap: ${at - endedAt} ms (prepared=$wasPrepared)")
        }
    }

    // The engine calls these on its own thread. Main runs them in the order they came.

    fun handleParagraphStart(index: Int, epoch: Int) {
        val at = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.Main) { onStarted(index, epoch, at) }
    }

    fun handleParagraphDone(index: Int, epoch: Int) {
        val at = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.Main) { onDone(index, epoch, at) }
    }

    fun handleParagraphError(index: Int, epoch: Int, error: String) {
        scope.launch(Dispatchers.Main) { onFailed(index, epoch, error) }
    }

    /** True for a callback of the current epoch, after committing the prepared chapter if it is the first of it. */
    private fun acceptCallback(index: Int, epoch: Int, at: Long): Boolean {
        val next = prepared
        if (next != null && epoch == next.epoch) return commitPreparedChapter(next, at)
        if (epoch != currentEpoch) AppLogger.d(TAG, "Ignoring callback of flushed paragraph $index")
        return epoch == currentEpoch
    }

    private fun onStarted(index: Int, epoch: Int, at: Long) {
        if (!acceptCallback(index, epoch, at)) return
        lastProgressTimestamp = at
        consecutiveErrorCount = 0
        logChapterGap(at, wasPrepared = false)
        onParagraphChanged(index, paragraphsProvider().getOrNull(index))
        isSpeakingLastParagraph = nextReadable(index + 1) == null
        prepareNextChapter()
    }

    private fun onDone(index: Int, epoch: Int, at: Long) {
        if (!acceptCallback(index, epoch, at)) return
        val currentIdx = currentParagraphIndexProvider()
        if (index != currentIdx) {
            AppLogger.d(TAG, "Ignoring end of stale paragraph $index (current is $currentIdx)")
            return
        }
        lastProgressTimestamp = at
        val isLast = nextReadable(index + 1) == null

        val novelId = currentNovelIdProvider()
        if (currentSourceProvider() == PlaybackSource.READER && novelId != null) {
            onProgressSaveRequested(novelId, currentChapterIndexProvider(), index, isLast)
        }

        if (!isPlayingProvider()) return

        if (!isLast) {
            nextReadable(lastEnqueuedParagraphIndex + 1)?.let { enqueueParagraph(it, TextToSpeech.QUEUE_ADD) }
            return
        }

        isSpeakingLastParagraph = false
        if (currentSourceProvider() == PlaybackSource.READER) endedChapter = currentChapterIdProvider() to at
        val next = prepared
        if (next != null && confirm(next) != null) {
            isAwaitingPreparedStart = true
            AudioCueManager.playChapterChange()
            return
        }
        if (next != null) flush()
        advance()
    }

    private fun onFailed(index: Int, epoch: Int, error: String) {
        val isInterrupted = error.contains("-2") || error.contains("interrupted", ignoreCase = true)
        val next = prepared
        if (next != null && epoch == next.epoch && !isInterrupted) {
            AppLogger.w(TAG, "Prepared chapter ${next.chapter.chapter.title} failed to speak: $error")
            prepared = null
            if (isAwaitingPreparedStart) {
                flush()
                advance()
            }
            return
        }
        if (epoch != currentEpoch || index != currentParagraphIndexProvider()) {
            AppLogger.d(TAG, "Ignoring error of stale paragraph $index: $error")
            return
        }
        if (isInterrupted) {
            AppLogger.d(TAG, "Ignoring interrupted error for paragraph $index: $error")
            return
        }
        AppLogger.w(TAG, "TTS Error on paragraph $index: $error")
        consecutiveErrorCount++
        if (consecutiveErrorCount >= 3) {
            AppLogger.e(TAG, "Stopping playback: encountered $consecutiveErrorCount consecutive TTS errors (last error: $error)")
            showToast("Playback stopped due to recurring TTS error: $error")
            onPauseRequested()
            consecutiveErrorCount = 0
            return
        }

        val following = index + 1
        if (following < paragraphsProvider().size && isPlayingProvider()) {
            scope.launch(Dispatchers.Main) {
                delay(120)
                if (isPlayingProvider() && epoch == currentEpoch) {
                    onParagraphChanged(following, paragraphsProvider().getOrNull(following))
                    speakCurrentParagraph()
                }
            }
        } else {
            onPauseRequested()
        }
    }

    private companion object {
        const val TAG = "CoordinatorSpeechQueue"
        const val WATCHDOG_INTERVAL_MS = 3000L
        const val STALL_LIMIT_MS = 4500L
        const val MAX_EMPTY_CHAPTERS = 5

        /** A chapter change may load a file and start a new utterance, so it gets more time. */
        const val CHAPTER_CHANGE_LIMIT_MS = 6000L
    }
}
