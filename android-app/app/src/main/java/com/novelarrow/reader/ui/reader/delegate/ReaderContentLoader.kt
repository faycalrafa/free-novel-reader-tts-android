package com.novelarrow.reader.ui.reader.delegate

import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.parser.ChapterParser
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.ui.reader.ReaderUiState
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderContentLoader(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<ReaderUiState>,
    private val libraryRepository: LibraryRepository,
    private val playbackDelegateProvider: () -> ReaderPlaybackDelegate
) {
    /** Number of the newest chapter load; an older one that finishes later must not replace its text. */
    private var latestLoad = 0

    private fun isPlayerPlaying(novelId: String?): Boolean {
        val progress = AudioPlaybackCoordinator.playbackProgressState.value
        return progress.isPlaying && progress.source == PlaybackSource.READER && progress.novelId == novelId
    }

    fun syncActiveProgress(
        novelId: String? = uiState.value.currentNovel?.id,
        chapterIndex: Int,
        chapterId: String? = null,
        paragraphIndex: Int = uiState.value.currentParagraphIndex,
        isCompleted: Boolean = false
    ) {
        if (novelId == null) return
        uiState.update { state ->
            val novelIdx = state.novels.indexOfFirst { it.id == novelId }
            val updatedNovels = if (novelIdx >= 0) {
                val existing = state.novels[novelIdx]
                val nextChapterId = chapterId ?: existing.currentChapterId
                if (existing.currentChapterIndex == chapterIndex && existing.currentChapterId == nextChapterId) {
                    state.novels
                } else {
                    state.novels.toMutableList().apply {
                        this[novelIdx] = existing.copy(
                            currentChapterIndex = chapterIndex,
                            currentChapterId = nextChapterId
                        )
                    }
                }
            } else {
                state.novels
            }

            val isCurrentNovel = state.currentNovel?.id == novelId
            val updatedCurrentNovel = if (isCurrentNovel) {
                val curNov = state.currentNovel
                val nextChapterId = chapterId ?: curNov.currentChapterId
                if (curNov.currentChapterIndex == chapterIndex && curNov.currentChapterId == nextChapterId) {
                    curNov
                } else {
                    curNov.copy(
                        currentChapterIndex = chapterIndex,
                        currentChapterId = nextChapterId
                    )
                }
            } else {
                state.currentNovel
            }

            if (!isCurrentNovel) {
                return@update state.copy(
                    novels = updatedNovels,
                    currentNovel = updatedCurrentNovel
                )
            }

            val currentChap = state.currentChapter
            val isSameChapter = currentChap != null &&
                ((chapterId != null && currentChap.id == chapterId) || currentChap.orderIndex == chapterIndex)
            val updatedCurrentChapter = if (isSameChapter) {
                val cur = currentChap
                val nextCompleted = isCompleted || cur.isCompleted
                if (cur.lastReadParagraphIndex == paragraphIndex && cur.isCompleted == nextCompleted) {
                    cur
                } else {
                    cur.copy(
                        lastReadParagraphIndex = paragraphIndex,
                        isCompleted = nextCompleted
                    )
                }
            } else {
                currentChap
            }

            val chapterOrderChanged = currentChap != null && currentChap.orderIndex != chapterIndex
            val completionFlipped = currentChap != null && isSameChapter && isCompleted && !currentChap.isCompleted
            val updatedChapters = if (chapterOrderChanged || completionFlipped) {
                val targetIdx = state.chapters.indexOfFirst { chap ->
                    (chapterId != null && chap.id == chapterId) || chap.orderIndex == chapterIndex
                }
                if (targetIdx >= 0) {
                    val existing = state.chapters[targetIdx]
                    val nextCompleted = isCompleted || existing.isCompleted
                    if (existing.lastReadParagraphIndex == paragraphIndex && existing.isCompleted == nextCompleted) {
                        state.chapters
                    } else {
                        state.chapters.toMutableList().apply {
                            this[targetIdx] = existing.copy(
                                lastReadParagraphIndex = paragraphIndex,
                                isCompleted = nextCompleted
                            )
                        }
                    }
                } else {
                    state.chapters
                }
            } else {
                state.chapters
            }

            state.copy(
                novels = updatedNovels,
                currentNovel = updatedCurrentNovel,
                chapters = updatedChapters,
                currentChapter = updatedCurrentChapter,
                currentParagraphIndex = paragraphIndex
            )
        }
    }

    suspend fun refreshCurrentNovelState(updatedNovel: Novel) {
        val chapters = libraryRepository.getChapters(updatedNovel.id)
        val curChap = uiState.value.currentChapter
        val newCurrentChap = if (curChap != null) {
            chapters.firstOrNull { it.id == curChap.id } ?: chapters.getOrNull(updatedNovel.currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))
        } else {
            chapters.getOrNull(updatedNovel.currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)))
        }

        uiState.update {
            it.copy(
                currentNovel = updatedNovel,
                chapters = chapters,
                currentChapter = newCurrentChap ?: it.currentChapter
            )
        }
    }

    fun selectNovel(novel: Novel) {
        scope.launch {
            uiState.update { it.copy(isLoading = true, lastActiveNovelId = novel.id) }
            val freshNovel = libraryRepository.getNovel(novel.id) ?: novel
            latestLoad++ // A chapter of the previous novel that is still loading must not show up here.
            uiState.update { it.copy(currentNovel = freshNovel, isPlaying = isPlayerPlaying(freshNovel.id)) }
            val chapters = libraryRepository.getChapters(freshNovel.id)
            val activeProgress = AudioPlaybackCoordinator.playbackProgressState.value
            val isPlayingThisNovel = activeProgress.source == PlaybackSource.READER && activeProgress.novelId == freshNovel.id
            val playerChapterIdx = if (isPlayingThisNovel) chapters.indexOfFirst { it.id == activeProgress.chapterId } else -1
            val chapterIdx = if (playerChapterIdx >= 0) {
                playerChapterIdx
            } else if (freshNovel.currentChapterId != null) {
                val idx = chapters.indexOfFirst { it.id == freshNovel.currentChapterId }
                if (idx >= 0) idx else freshNovel.currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
            } else {
                freshNovel.currentChapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
            }
            val currentChapter = chapters.getOrNull(chapterIdx)

            uiState.update {
                it.copy(
                    chapters = chapters,
                    currentChapter = currentChapter,
                    isLoading = false,
                    isTtsDockVisible = true
                )
            }

            if (currentChapter != null) {
                loadChapterContent(currentChapter, restoreProgress = true)
            }
        }
    }

    fun saveCurrentChapterProgress() {
        val novel = uiState.value.currentNovel ?: return
        val chapter = uiState.value.currentChapter ?: return
        // Right after another novel was picked, the chapter on screen still belongs to the previous one.
        if (chapter.novelId != novel.id) return
        val currentIdx = uiState.value.currentParagraphIndex
        val total = uiState.value.paragraphs.size
        val isCompleted = total > 0 && currentIdx >= total - 1

        syncActiveProgress(
            novelId = novel.id,
            chapterIndex = chapter.orderIndex,
            chapterId = chapter.id,
            paragraphIndex = currentIdx,
            isCompleted = isCompleted
        )

        scope.launch {
            libraryRepository.updateChapterProgress(
                novelId = novel.id,
                chapterIndex = chapter.orderIndex,
                paragraphIndex = currentIdx,
                scrollOffset = 0,
                isCompleted = isCompleted,
                chapterId = chapter.id
            )
        }
    }

    fun selectChapter(index: Int, forceStartAtBeginning: Boolean = false) {
        val currentChaps = uiState.value.chapters
        if (index !in currentChaps.indices) return
        val wasPlaying = isPlayerPlaying(uiState.value.currentNovel?.id)

        if (wasPlaying) {
            AudioPlaybackCoordinator.pause()
        }

        val currentChap = uiState.value.currentChapter
        if (currentChap != null && currentChap.orderIndex != index) {
            saveCurrentChapterProgress()
        }

        val chapters = uiState.value.chapters
        val chapter = chapters[index]

        val curNovel = uiState.value.currentNovel
        if (curNovel != null) {
            syncActiveProgress(
                novelId = curNovel.id,
                chapterIndex = index,
                chapterId = chapter.id,
                paragraphIndex = if (forceStartAtBeginning) 0 else chapter.lastReadParagraphIndex
            )
        }

        scope.launch {
            val isShown = loadChapterContent(chapter, restoreProgress = !forceStartAtBeginning)
            if (wasPlaying && isShown) {
                val startPara = if (forceStartAtBeginning) 0 else uiState.value.currentParagraphIndex
                playbackDelegateProvider().speakAtParagraph(startPara)
            }
        }
    }

    /** Shows [chapter] and returns true, or false when loading failed or a newer load replaced it. */
    suspend fun loadChapterContent(chapter: Chapter, restoreProgress: Boolean): Boolean {
        val loadId = ++latestLoad
        uiState.update { it.copy(isLoading = true, currentChapter = chapter) }
        try {
            val content = libraryRepository.readChapterContent(chapter)
            val settings = uiState.value.settings
            val parseResult = withContext(Dispatchers.Default) {
                ChapterParser.parseWithDiagnostics(
                    content = content,
                    fileName = chapter.title,
                    contentSelector = settings.contentSelector,
                    contentSelectorEnabled = settings.contentSelectorEnabled,
                    pronunciationRules = settings.pronunciationRules,
                    pronunciationRulesEnabled = settings.pronunciationRulesEnabled,
                    skipWords = settings.skipWords,
                    skipWordsEnabled = settings.skipWordsEnabled,
                    skipWordsIgnoreSymbols = settings.skipWordsIgnoreSymbols,
                    headerSkipString = settings.headerSkipString,
                    headerSkipEnabled = settings.headerSkipEnabled,
                    footerSkipString = settings.footerSkipString,
                    footerSkipEnabled = settings.footerSkipEnabled,
                    headerSkipRules = settings.headerSkipRules,
                    footerSkipRules = settings.footerSkipRules,
                    folderPath = chapter.fileUri.ifBlank { uiState.value.currentNovel?.rootTreeUri },
                    novelUrl = chapter.webSourceUrl ?: uiState.value.currentNovel?.webUrl,
                    contentSelectors = settings.contentSelectors,
                    ignoredSelectors = settings.ignoredSelectors
                )
            }
            val rawParagraphs = parseResult.paragraphs
            val paragraphs = ChapterParser.mergeShortParagraphs(rawParagraphs, minWordThreshold = 10)
            if (loadId != latestLoad) return false

            val novel = uiState.value.currentNovel
            val activeProgress = AudioPlaybackCoordinator.playbackProgressState.value
            val isPlayerOnThisNovel = activeProgress.source == PlaybackSource.READER && activeProgress.novelId == novel?.id
            val isPlayingThisNovel = isPlayerPlaying(novel?.id)
            val isPlayerOnThisChapter = isPlayerOnThisNovel && activeProgress.chapterId == chapter.id

            val targetIndex = if (isPlayerOnThisChapter && (isPlayingThisNovel || restoreProgress)) {
                activeProgress.currentParagraphIndex.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
            } else if (restoreProgress) {
                chapter.lastReadParagraphIndex.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
            } else {
                0
            }

            if (novel != null) {
                syncActiveProgress(
                    novelId = novel.id,
                    chapterIndex = chapter.orderIndex,
                    chapterId = chapter.id,
                    paragraphIndex = targetIndex,
                    isCompleted = chapter.isCompleted
                )
            }

            uiState.update {
                it.copy(
                    paragraphs = paragraphs,
                    currentParagraphIndex = targetIndex,
                    isLoading = false,
                    isPlaying = isPlayingThisNovel,
                    activeRuleImpacts = parseResult.ruleImpacts,
                    isTtsDockVisible = true
                )
            }

            // While this novel plays, only the player stores its position.
            if (novel != null && !isPlayingThisNovel) {
                libraryRepository.updateChapterProgress(
                    novelId = novel.id,
                    chapterIndex = chapter.orderIndex,
                    paragraphIndex = targetIndex,
                    scrollOffset = chapter.lastScrollOffset,
                    isCompleted = chapter.isCompleted,
                    chapterId = chapter.id
                )
                if (loadId != latestLoad) return false
            }
            playbackDelegateProvider().updatePlaybackServiceNotification()
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e("ReaderContentLoader", "Failed to load chapter ${chapter.title}: ${e.message}", e)
            if (loadId != latestLoad) return false
            uiState.update {
                it.copy(
                    isLoading = false,
                    toastMessage = "Failed to load chapter: ${e.message}"
                )
            }
            return false
        }
    }
}
