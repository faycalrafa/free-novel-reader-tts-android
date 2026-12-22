package com.novelarrow.reader.playback

import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.LibraryStateManager
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The chapter the player is on when a change is requested. */
internal data class PlayingChapter(
    val novelId: String,
    val novelTitle: String,
    val chapterId: String?,
    val chapterIndex: Int
)

/** A chapter that is loaded and ready to play. */
internal data class LoadedChapter(
    val novelId: String,
    val novelTitle: String,
    val chapter: Chapter,
    val chapterIndex: Int,
    val totalChapters: Int,
    val paragraphs: List<Paragraph>
)

/**
 * Runs at most one chapter change at a time. A newer request replaces the running one and counts from
 * its target, so two quick "next" calls advance two chapters and an outdated load is never committed.
 */
internal class ChapterTransitionController(
    private val scope: CoroutineScope,
    private val libraryRepositoryProvider: () -> LibraryRepository?,
    private val settingsRepositoryProvider: () -> SettingsRepository?,
    private val playingChapterProvider: () -> PlayingChapter?,
    private val onChapterReady: (LoadedChapter) -> Unit,
    private val onFollowingLoaded: () -> Unit,
    private val onPlaybackEnded: () -> Unit
) {

    private val lock = Any()
    private var job: Job? = null
    private var requestId = 0

    /** Steps requested but not yet resolved to a chapter, because that needs the chapter list. */
    private var pendingSteps = 0
    private var pendingTargetIndex = 0

    var pendingTargetChapterId: String? = null
        private set

    /** True while a chapter change is loading. */
    val isRunning: Boolean get() = synchronized(lock) { job != null }

    /** True while a change that a pause stopped waits for [resume]. */
    val isInterrupted: Boolean get() = synchronized(lock) { job == null && hasTarget() }

    private fun hasTarget() = pendingTargetChapterId != null || pendingSteps != 0

    /** Changes chapter by [direction] (+1 next, -1 previous) from the pending target, or from the playing chapter. */
    fun request(direction: Int) {
        synchronized(lock) {
            val playing = playingChapterProvider() ?: return
            pendingSteps += direction
            start(playing)
        }
    }

    /** Continues a change interrupted by a pause. Returns false when there is none. */
    fun resume(): Boolean = synchronized(lock) {
        if (!hasTarget()) return false
        val playing = playingChapterProvider() ?: return false
        start(playing)
        true
    }

    /** Stops the running change. The target is forgotten unless [keepTarget], which is for a pause. */
    fun cancel(keepTarget: Boolean = false) {
        synchronized(lock) {
            requestId++
            job?.cancel()
            job = null
            if (!keepTarget) clearTarget()
        }
    }

    private fun clearTarget() {
        pendingTargetChapterId = null
        pendingSteps = 0
    }

    private fun start(playing: PlayingChapter) {
        val repository = libraryRepositoryProvider()
        if (repository == null) {
            AppLogger.w(TAG, "Cannot change chapter: LibraryRepository is null")
            clearTarget()
            return
        }
        job?.cancel()
        val id = ++requestId
        job = scope.launch(Dispatchers.IO) {
            try {
                changeChapter(id, playing, repository)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Changing chapter failed in novel ${playing.novelId}: ${e.message}", e)
                withContext(Dispatchers.Main) { if (finish(id)) onPlaybackEnded() }
            }
        }
    }

    private suspend fun changeChapter(id: Int, playing: PlayingChapter, repository: LibraryRepository) {
        val chapters = repository.getChapters(playing.novelId)
        val targetIndex = resolveTarget(id, playing, chapters) ?: return
        if (targetIndex < 0) {
            finish(id)
            return
        }
        if (targetIndex >= chapters.size) {
            withContext(Dispatchers.Main) {
                if (finish(id)) {
                    AppLogger.i(TAG, "All chapters in novel completed, playing folder done sound cue")
                    AudioCueManager.playFolderDone()
                    onPlaybackEnded()
                }
            }
            return
        }

        AudioCueManager.playChapterChange()
        val target = chapters[targetIndex]
        val paragraphs = ChapterPreloader.getOrLoad(repository, settings(), target).paragraphs

        withContext(Dispatchers.Main) {
            if (finish(id)) {
                onChapterReady(
                    LoadedChapter(playing.novelId, playing.novelTitle, target, targetIndex, chapters.size, paragraphs)
                )
            }
        }
    }

    /**
     * Turns the requested steps into an index of [chapters] and stores it as the pending target.
     * Returns null for an outdated request, -1 before the first chapter and `chapters.size` after the last.
     */
    private fun resolveTarget(id: Int, playing: PlayingChapter, chapters: List<Chapter>): Int? = synchronized(lock) {
        if (id != requestId) return null
        val hadTarget = pendingTargetChapterId != null
        val baseId = pendingTargetChapterId ?: playing.chapterId
        val oldIndex = if (hadTarget) pendingTargetIndex else playing.chapterIndex
        val foundIndex = chapters.indexOfFirst { it.id == baseId }
        val steps = pendingSteps

        // When the base chapter was removed, the chapter now at its old index is already the next one.
        val removed = foundIndex < 0
        val wanted = if (removed) oldIndex + (if (steps > 0) steps - 1 else steps) else foundIndex + steps

        // Extra requests at an edge stop at the edge chapter instead of dropping the change.
        val atEnd = if (removed) oldIndex >= chapters.size else foundIndex == chapters.lastIndex
        val atStart = (if (removed) oldIndex else foundIndex) <= 0
        if (chapters.isEmpty()) return if (steps < 0) -1 else 0
        if (!hadTarget && steps > 0 && atEnd) return chapters.size
        if (!hadTarget && steps < 0 && atStart) return -1

        val index = wanted.coerceIn(0, chapters.lastIndex)
        pendingTargetChapterId = chapters[index].id
        pendingTargetIndex = index
        pendingSteps = 0
        index
    }

    /** Ends request [id]; false when it is no longer the latest one and must not change anything. */
    private fun finish(id: Int): Boolean = synchronized(lock) {
        if (id != requestId || job == null) return false
        job = null
        clearTarget()
        true
    }

    private fun settings(): ReaderSettings = settingsRepositoryProvider()?.getSettings() ?: ReaderSettings()

    /** The loaded chapter after the playing one, and what its text depends on. */
    private class Following(val chapter: Chapter, val paragraphs: List<Paragraph>, val parseKey: ParseKey, val editCount: Int)

    // Used on Main only.
    private var following: Following? = null
    private var followingJob: Job? = null
    private var followingBaseId: String? = null

    /**
     * The chapter after the playing one, if it is loaded, still follows it and the filters did not change.
     * Otherwise returns null and starts loading it; [onFollowingLoaded] tells when it is there. Call on Main.
     */
    fun followingChapter(): LoadedChapter? {
        val playing = playingChapterProvider() ?: return null
        currentFollowing(playing)?.let { return it }
        if (followingJob?.isActive != true || followingBaseId != playing.chapterId) loadFollowing(playing)
        return null
    }

    private fun currentFollowing(playing: PlayingChapter): LoadedChapter? {
        val loaded = following ?: return null
        if (loaded.editCount != ChapterPreloader.editCount || loaded.parseKey != ParseKey(settings())) return null
        // Only the cached list can be read on Main. Without it the chapter counts as unknown.
        val chapters = LibraryStateManager.chaptersCache[playing.novelId] ?: return null
        val index = chapters.indexOfFirst { it.id == playing.chapterId }
        val chapter = if (index >= 0) chapters.getOrNull(index + 1) else null
        if (chapter == null || chapter.id != loaded.chapter.id || chapter.fileUri != loaded.chapter.fileUri) return null
        return LoadedChapter(playing.novelId, playing.novelTitle, chapter, index + 1, chapters.size, loaded.paragraphs)
    }

    private fun loadFollowing(playing: PlayingChapter) {
        val repository = libraryRepositoryProvider() ?: return
        followingJob?.cancel()
        following = null
        followingBaseId = playing.chapterId
        followingJob = scope.launch(Dispatchers.Main) {
            try {
                val chapters = repository.getChapters(playing.novelId)
                val index = chapters.indexOfFirst { it.id == playing.chapterId }
                val chapter = (if (index >= 0) chapters.getOrNull(index + 1) else null) ?: return@launch
                val settings = settings()
                val editCount = ChapterPreloader.editCount
                val parsed = ChapterPreloader.getOrLoad(repository, settings, chapter)
                following = Following(chapter, parsed.paragraphs, ParseKey(settings), editCount)
                onFollowingLoaded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w(TAG, "Loading the chapter after ${playing.chapterId} failed: ${e.message}", e)
            }
        }
    }

    private companion object {
        const val TAG = "ChapterTransitionController"
    }
}
