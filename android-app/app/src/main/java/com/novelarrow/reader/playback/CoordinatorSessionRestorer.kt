package com.novelarrow.reader.playback

import android.content.Context
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.ScanCommitMerger
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object CoordinatorSessionRestorer {

    private const val TAG = "CoordinatorSessionRestorer"

    fun restoreLastHearingSession(
        scope: CoroutineScope,
        navigator: CoordinatorPlaybackNavigator,
        contextProvider: () -> Context?,
        libraryRepositoryProvider: () -> LibraryRepository?,
        settingsRepositoryProvider: () -> SettingsRepository?,
        isPlayingFlow: MutableStateFlow<Boolean>,
        playbackProgressFlow: MutableStateFlow<PlaybackProgress>,
        onSpeakParagraph: () -> Unit,
        updateServiceState: () -> Unit,
        ensureServiceRunning: (Context) -> Unit,
        autoPlay: Boolean = false,
        callback: (() -> Unit)? = null
    ) {
        val ticket = navigator.beginSession(autoPlayWhenLoaded = autoPlay)

        /** Shows the restored session and starts it, unless a newer session or a pause came first. */
        suspend fun commit(applySession: (startNow: Boolean) -> Unit) = withContext(Dispatchers.Main) {
            val startNow = navigator.takeAutoPlay(ticket)
            if (navigator.isCurrentSession(ticket)) {
                applySession(startNow)
                contextProvider()?.let { ctx -> ensureServiceRunning(ctx) }
                updateServiceState()
                if (startNow) {
                    isPlayingFlow.value = true
                    onSpeakParagraph()
                }
            } else {
                AppLogger.d(TAG, "Dropping restored session: a newer one was started")
            }
            callback?.invoke()
        }

        suspend fun giveUp(reason: String) {
            AppLogger.w(TAG, "Cannot restore hearing session: $reason")
            withContext(Dispatchers.Main) {
                navigator.abandonAutoPlay(ticket)
                callback?.invoke()
            }
        }

        scope.launch(Dispatchers.IO) {
            try {
                if (navigator.lastActiveSource == PlaybackSource.BROWSER && navigator.lastActiveBrowserParagraphs.isNotEmpty()) {
                    commit { startNow -> applyBrowserSession(navigator, playbackProgressFlow, startNow) }
                    return@launch
                }

                val repo = libraryRepositoryProvider() ?: return@launch giveUp("LibraryRepository is null")
                val lastActiveId = repo.getLastActiveNovelId()
                val novels = repo.getNovels()
                val novel = novels.firstOrNull { it.id == lastActiveId } ?: novels.firstOrNull()
                    ?: return@launch giveUp("no novel available")
                val chapters = repo.getChapters(novel.id)
                if (chapters.isEmpty()) return@launch giveUp("no chapters found for novel ${novel.title}")

                val chapterIndex = ScanCommitMerger.resolveChapterIndex(chapters, novel.currentChapterId, novel.currentChapterIndex)
                val chapter = chapters[chapterIndex]
                val paragraphs = ChapterPreloader.getOrLoad(
                    repo, settingsRepositoryProvider()?.getSettings() ?: ReaderSettings(), chapter, novel
                ).paragraphs
                if (paragraphs.isEmpty()) return@launch giveUp("chapter ${chapter.title} has no text")

                commit { startNow ->
                    navigator.applyReaderSession(
                        novelId = novel.id,
                        novelTitle = novel.title,
                        chapterId = chapter.id,
                        chapterTitle = chapter.displayTitle,
                        chapterIndex = chapterIndex,
                        totalChapters = chapters.size,
                        paragraphs = paragraphs,
                        paragraphIndex = chapter.lastReadParagraphIndex,
                        isPlaying = startNow
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Restoring hearing session failed: ${e.message}", e)
                giveUp("${e.message}")
            }
        }
    }

    private fun applyBrowserSession(
        navigator: CoordinatorPlaybackNavigator,
        playbackProgressFlow: MutableStateFlow<PlaybackProgress>,
        isPlaying: Boolean
    ) {
        val paragraphs = navigator.lastActiveBrowserParagraphs
        val title = navigator.lastActiveBrowserChapterTitle
        val idx = navigator.lastActiveBrowserParagraphIndex.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
        navigator.currentSource = PlaybackSource.BROWSER
        navigator.currentNovelId = null
        navigator.currentNovelTitle = AppText.get(R.string.playback_web_reading)
        navigator.currentChapterId = null
        navigator.currentChapterTitle = title
        navigator.currentChapterIndex = 0
        navigator.totalChaptersCount = 1
        navigator.currentParagraphs = paragraphs
        navigator.totalParagraphsCount = paragraphs.size
        navigator.currentParagraphIndex = idx
        navigator.progressText = PositionText.paragraph(idx, paragraphs.size)
        playbackProgressFlow.update {
            it.copy(
                isPlaying = isPlaying,
                source = PlaybackSource.BROWSER,
                novelId = null,
                novelTitle = navigator.currentNovelTitle,
                chapterId = null,
                chapterTitle = title,
                chapterIndex = 0,
                totalChapters = 1,
                currentParagraphIndex = idx,
                totalParagraphs = paragraphs.size,
                currentParagraphText = paragraphs.getOrNull(idx)?.spokenText ?: "",
                previousParagraphText = paragraphs.getOrNull(idx - 1)?.spokenText ?: "",
                nextParagraphText = paragraphs.getOrNull(idx + 1)?.spokenText ?: ""
            )
        }
    }

    fun playNovelChapterById(
        scope: CoroutineScope,
        navigator: CoordinatorPlaybackNavigator,
        contextProvider: () -> Context?,
        libraryRepositoryProvider: () -> LibraryRepository?,
        settingsRepositoryProvider: () -> SettingsRepository?,
        updateServiceState: () -> Unit,
        ensureServiceRunning: (Context) -> Unit,
        novelId: String,
        chapterId: String? = null,
        startParagraphIndex: Int? = null,
        autoPlay: Boolean = true,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val ticket = navigator.beginSession(autoPlayWhenLoaded = autoPlay)

        suspend fun giveUp(reason: String) {
            AppLogger.w(TAG, "Cannot play novel id=$novelId: $reason")
            withContext(Dispatchers.Main) {
                navigator.takeAutoPlay(ticket)
                onComplete?.invoke(false)
            }
        }

        scope.launch(Dispatchers.IO) {
            try {
                val repo = libraryRepositoryProvider() ?: return@launch giveUp("LibraryRepository is null")
                val novel = repo.getNovel(novelId) ?: return@launch giveUp("novel not found")
                val chapters = repo.getChapters(novelId)
                if (chapters.isEmpty()) return@launch giveUp("no chapters found")

                val requestedIndex = if (chapterId.isNullOrBlank()) -1 else chapters.indexOfFirst { it.id == chapterId }
                val chapterIndex = if (requestedIndex >= 0) {
                    requestedIndex
                } else {
                    ScanCommitMerger.resolveChapterIndex(chapters, novel.currentChapterId, novel.currentChapterIndex)
                }
                val chapter = chapters[chapterIndex]
                val paragraphs = ChapterPreloader.getOrLoad(
                    repo, settingsRepositoryProvider()?.getSettings() ?: ReaderSettings(), chapter, novel
                ).paragraphs
                if (paragraphs.isEmpty()) return@launch giveUp("chapter ${chapter.title} has no text")
                val paragraphIndex = startParagraphIndex ?: chapter.lastReadParagraphIndex
                if (!navigator.isCurrentSession(ticket)) return@launch giveUp("a newer session was started")
                repo.setLastActiveNovelId(novelId)

                withContext(Dispatchers.Main) {
                    val startNow = navigator.takeAutoPlay(ticket)
                    val isCurrent = navigator.isCurrentSession(ticket)
                    val ctx = contextProvider()
                    if (isCurrent && startNow && ctx != null) {
                        navigator.playReaderChapter(
                            context = ctx,
                            novelId = novel.id,
                            novelTitle = novel.title,
                            chapterId = chapter.id,
                            chapterTitle = chapter.displayTitle,
                            chapterIndex = chapterIndex,
                            totalChapters = chapters.size,
                            paragraphs = paragraphs,
                            startParagraphIndex = paragraphIndex,
                            isPreMerged = true
                        )
                    } else if (isCurrent) {
                        navigator.applyReaderSession(
                            novelId = novel.id,
                            novelTitle = novel.title,
                            chapterId = chapter.id,
                            chapterTitle = chapter.displayTitle,
                            chapterIndex = chapterIndex,
                            totalChapters = chapters.size,
                            paragraphs = paragraphs,
                            paragraphIndex = paragraphIndex,
                            isPlaying = false
                        )
                        if (ctx != null) ensureServiceRunning(ctx)
                        updateServiceState()
                    }
                    onComplete?.invoke(isCurrent)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "playNovelChapterById failed for novel=$novelId chapter=$chapterId: ${e.message}", e)
                giveUp("${e.message}")
            }
        }
    }
}
