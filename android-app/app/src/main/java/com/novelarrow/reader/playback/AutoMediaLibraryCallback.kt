package com.novelarrow.reader.playback

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class AutoMediaLibraryCallback(
    private val context: Context,
    private val provider: AutoMediaLibraryProvider,
    private val customLayout: List<CommandButton> = emptyList(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val dispatchPlay: () -> Unit = { NovelAudioPlaybackService.dispatchPlay() },
    private val dispatchPause: () -> Unit = { NovelAudioPlaybackService.dispatchPause() },
    private val dispatchPrevPara: () -> Unit = { NovelAudioPlaybackService.dispatchPrevPara() },
    private val dispatchNextPara: () -> Unit = { NovelAudioPlaybackService.dispatchNextPara() },
    private val dispatchPrevChap: () -> Unit = { NovelAudioPlaybackService.dispatchPrevChap() },
    private val dispatchNextChap: () -> Unit = { NovelAudioPlaybackService.dispatchNextChap() },
    private val dispatchStop: () -> Unit = { NovelAudioPlaybackService.dispatchStop() },
    private val dispatchCycleSpeed: () -> Unit = { AudioPlaybackCoordinator.cycleSpeechRate() },
    private val playChapterById: (novelId: String, chapterId: String?) -> Unit = { novelId, chapterId ->
        AudioPlaybackCoordinator.playNovelChapterById(novelId, chapterId, autoPlay = true)
    },
    private val playAudioFile: (File) -> Unit = { file ->
        AudioPlaybackCoordinator.playAudioFile(file)
    },
    private val restoreLastSession: () -> Unit = {
        AudioPlaybackCoordinator.restoreLastHearingSession(autoPlay = true)
    },
    private val isPlayingProvider: () -> Boolean = { AudioPlaybackCoordinator.isPlayingState.value },
    private val customLayoutProvider: () -> List<CommandButton> = { customLayout }
) : MediaLibrarySession.Callback {

    companion object {
        private const val TAG = "AutoMediaLibraryCallback"
        private const val SEARCH_NOTIFY_LIMIT = 50
    }

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): MediaSession.ConnectionResult {
        return try {
            val layout = customLayoutProvider().ifEmpty { customLayout }
            val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSessionPlayerDelegate.buildAvailableSessionCommands(includeLibraryCommands = true)
                )
                .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
            if (layout.isNotEmpty()) {
                builder.setCustomLayout(layout)
            }
            builder.build()
        } catch (e: Exception) {
            AppLogger.e(TAG, "onConnect failed for ${controller.packageName}: ${e.message}", e)
            MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
        }
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<MediaItem>> {
        return try {
            Futures.immediateFuture(LibraryResult.ofItem(provider.getRootItem(), params))
        } catch (e: Exception) {
            AppLogger.e(TAG, "onGetLibraryRoot failed: ${e.message}", e)
            Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_INVALID_STATE))
        }
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        return futureFromSuspend(
            label = "onGetChildren($parentId)",
            fallback = { LibraryResult.ofItemList(ImmutableList.of(), params) }
        ) {
            val items = provider.getChildren(parentId, page, pageSize)
            LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
        }
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String
    ): ListenableFuture<LibraryResult<MediaItem>> {
        return futureFromSuspend(
            label = "onGetItem($mediaId)",
            fallback = { LibraryResult.ofError(LibraryResult.RESULT_ERROR_INVALID_STATE) }
        ) {
            val item = provider.getItem(mediaId)
            if (item != null) {
                LibraryResult.ofItem(item, null)
            } else {
                AppLogger.w(TAG, "onGetItem could not find mediaId='$mediaId'")
                LibraryResult.ofError(LibraryResult.RESULT_ERROR_INVALID_STATE)
            }
        }
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>
    ): ListenableFuture<MutableList<MediaItem>> {
        return futureFromSuspend(
            label = "onAddMediaItems(${mediaItems.size})",
            fallback = { mediaItems.toMutableList() }
        ) {
            val resolved = resolveMediaItems(mediaItems)
            dispatchOrFallback(mediaItems, resolved)
            resolved.toMutableList()
        }
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        return futureFromSuspend(
            label = "onSetMediaItems(${mediaItems.size})",
            fallback = { MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L) }
        ) {
            val resolved = resolveMediaItems(mediaItems)
            if (resolved.isEmpty()) {
                return@futureFromSuspend MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
            }
            val safeIndex = if (startIndex in resolved.indices) startIndex else 0
            dispatchOrFallback(mediaItems, resolved, preferredIndex = safeIndex)
            MediaSession.MediaItemsWithStartPosition(resolved, safeIndex, startPositionMs)
        }
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> {
        return futureFromSuspend(
            label = "onSearch($query)",
            fallback = { LibraryResult.ofVoid(params) }
        ) {
            val matches = provider.search(query, 0, SEARCH_NOTIFY_LIMIT)
            session.notifySearchResultChanged(browser, query, matches.size, params)
            LibraryResult.ofVoid(params)
        }
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        return futureFromSuspend(
            label = "onGetSearchResult($query)",
            fallback = { LibraryResult.ofItemList(ImmutableList.of(), params) }
        ) {
            val matches = provider.search(query, page, pageSize)
            LibraryResult.ofItemList(ImmutableList.copyOf(matches), params)
        }
    }

    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        return futureFromSuspend(
            label = "onPlaybackResumption",
            fallback = { MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L) }
        ) {
            val items = provider.buildResumptionPlaylist()
            if (items.isNotEmpty()) {
                restoreLastSession()
            } else {
                AppLogger.w(TAG, "onPlaybackResumption found no active novel to resume")
            }
            MediaSession.MediaItemsWithStartPosition(items, 0, 0L)
        }
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
    ): ListenableFuture<SessionResult> {
        return try {
            val handled = MediaSessionPlayerDelegate.handleCustomAction(
                action = customCommand.customAction,
                dispatchPlay = dispatchPlay,
                dispatchPause = dispatchPause,
                dispatchPrevPara = dispatchPrevPara,
                dispatchNextPara = dispatchNextPara,
                dispatchPrevChap = dispatchPrevChap,
                dispatchNextChap = dispatchNextChap,
                dispatchStop = dispatchStop,
                dispatchCycleSpeed = dispatchCycleSpeed,
                isPlayingProvider = isPlayingProvider
            )
            val resultCode = if (handled) {
                SessionResult.RESULT_SUCCESS
            } else {
                AppLogger.w(TAG, "Unsupported custom command: ${customCommand.customAction}")
                SessionResult.RESULT_ERROR_NOT_SUPPORTED
            }
            Futures.immediateFuture(SessionResult(resultCode))
        } catch (e: Exception) {
            AppLogger.e(TAG, "onCustomCommand(${customCommand.customAction}) failed: ${e.message}", e)
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_UNKNOWN))
        }
    }

    override fun onMediaButtonEvent(
        session: MediaSession,
        controllerInfo: MediaSession.ControllerInfo,
        intent: Intent
    ): Boolean {
        return try {
            if (MediaSessionPlayerDelegate.handleMediaButtonEvent(context, intent)) {
                true
            } else {
                super.onMediaButtonEvent(session, controllerInfo, intent)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "onMediaButtonEvent failed: ${e.message}", e)
            false
        }
    }

    internal fun dispatchMediaItemId(mediaId: String): Boolean {
        return when (val parsed = AutoMediaIds.parse(mediaId)) {
            is ParsedAutoMediaId.Chapter -> {
                AppLogger.i(TAG, "Auto dispatch Chapter novelId=${parsed.novelId}, chapterId=${parsed.chapterId}")
                playChapterById(parsed.novelId, parsed.chapterId)
                true
            }
            is ParsedAutoMediaId.NovelContinue -> {
                AppLogger.i(TAG, "Auto dispatch NovelContinue novelId=${parsed.novelId}")
                playChapterById(parsed.novelId, null)
                true
            }
            is ParsedAutoMediaId.AudioFile -> {
                AppLogger.i(TAG, "Auto dispatch AudioFile path=${parsed.canonicalPath}")
                playAudioFile(File(parsed.canonicalPath))
                true
            }
            else -> {
                AppLogger.w(TAG, "Auto dispatch ignored non-playable mediaId='$mediaId' ($parsed)")
                false
            }
        }
    }

    internal suspend fun dispatchOrFallback(
        mediaItems: List<MediaItem>,
        resolved: List<MediaItem>,
        preferredIndex: Int? = null
    ) {
        val dispatched = if (preferredIndex != null && preferredIndex in resolved.indices) {
            dispatchMediaItemId(resolved[preferredIndex].mediaId)
        } else {
            resolved.firstOrNull { dispatchMediaItemId(it.mediaId) } != null
        }
        if (dispatched) return

        val query = mediaItems.firstNotNullOfOrNull {
            it.requestMetadata.searchQuery?.trim()?.takeIf(String::isNotEmpty)
        }
        if (query != null) {
            val match = provider.search(query, 0, 1).firstOrNull()
            if (match != null) {
                val hitDispatched = dispatchMediaItemId(match.mediaId)
                AppLogger.i(TAG, "searchQuery='$query' matched '${match.mediaId}' dispatched=$hitDispatched")
            } else {
                AppLogger.w(TAG, "searchQuery='$query' returned no playable match")
            }
        } else if (mediaItems.any { it.mediaId.isBlank() }) {
            AppLogger.i(TAG, "Blank mediaId fallback: restoring last session")
            restoreLastSession()
        }
    }

    private suspend fun resolveMediaItems(mediaItems: List<MediaItem>): List<MediaItem> =
        mediaItems.map { item ->
            if (item.mediaId.isBlank()) item else provider.getItem(item.mediaId) ?: item
        }

    private fun <T> futureFromSuspend(
        label: String,
        fallback: () -> T,
        block: suspend () -> T
    ): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        scope.launch {
            try {
                future.set(block())
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "AutoMediaLibraryCallback $label failed: ${e.message}", e)
                future.set(fallback())
            }
        }
        return future
    }
}
