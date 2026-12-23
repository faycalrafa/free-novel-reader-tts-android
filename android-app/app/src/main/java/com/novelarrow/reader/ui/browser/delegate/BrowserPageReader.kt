package com.novelarrow.reader.ui.browser.delegate

import android.app.Application
import com.novelarrow.reader.data.repository.BrowserPlaybackSessionManager
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.ui.browser.BrowserUiState
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Decides whether a page that finished loading is read aloud, and opens a tab to be read. */
class BrowserPageReader(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: StateFlow<BrowserUiState>,
    private val savedReadingPositions: MutableMap<String, Int>,
    private val playback: BrowserReadingPlaybackDelegate,
    private val selectTab: (String) -> Unit
) {
    /** Address the web view has finished loading, null while there is none. */
    private var finishedUrl: String? = null
    private var readWhenFinished = false

    fun onWebViewCreated() {
        finishedUrl = null
    }

    /** Shows a tab and reads it aloud from the saved paragraph; goes on if that tab is already being read. */
    fun openForReading(tabId: String) {
        val state = uiState.value
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return
        BrowserPlaybackSessionManager.getLastSession(application)?.let {
            if (it.url == tab.url) savedReadingPositions.putIfAbsent(it.url, it.paragraphIndex)
        }
        val isOpen = tabId == state.currentTabId && finishedUrl != null
        val isBrowserSession = AudioPlaybackCoordinator.playbackProgressState.value.source == PlaybackSource.BROWSER
        when {
            !isOpen -> {
                readWhenFinished = true
                if (tabId != state.currentTabId) selectTab(tabId)
            }
            isBrowserSession && state.isLiveReading -> if (!state.isLivePlaying) playback.resumeLiveReading()
            else -> playback.startLiveReading()
        }
    }

    fun onPageFinished(url: String) {
        finishedUrl = url
        playback.pageAutoReadJob?.cancel()
        playback.pageAutoReadJob = scope.launch {
            delay(SETTLE_MS)
            if (!isActive) return@launch
            if (readWhenFinished) {
                readWhenFinished = false
                playback.lastAutoReadUrl = url
                playback.startLiveReading()
            } else {
                readIfReading(url)
            }
        }
    }

    private fun readIfReading(url: String) {
        val state = uiState.value
        if (url != state.currentUrl) {
            AppLogger.d(TAG, "Page finished on background/different tab ($url vs ${state.currentUrl}), skipping reading switch")
            return
        }
        val audio = AudioPlaybackCoordinator.playbackProgressState.value
        if (audio.isPlaying && audio.source == PlaybackSource.READER) {
            AppLogger.d(TAG, "Audio is actively playing from Reader (Library), skipping browser auto-read on page finish for $url")
            return
        }
        val isTtsSessionActive = state.isLiveReading ||
            (audio.source == PlaybackSource.BROWSER && (audio.isPlaying || audio.totalParagraphs > 0))
        val isSameUrl = playback.lastAutoReadUrl == url
        if (isSameUrl && !state.isLivePlaying && state.isLiveReading) {
            AppLogger.d(TAG, "Browser live reading is currently paused on $url, preserving paused position")
            return
        }
        if (isTtsSessionActive) {
            if (!state.isLiveReading && !state.settings.autoReadNextChapter && !state.settings.ttsAutoStart) return
            if (isSameUrl && state.isLivePlaying) {
                AppLogger.d(TAG, "Page $url is already actively playing, skipping duplicate auto-read")
                return
            }
            playback.lastAutoReadUrl = url
            playback.startLiveReadingInternal(forceStartAtBeginning = !isSameUrl)
        } else if (state.isReaderMode) {
            playback.enterReadingMode()
        }
    }

    private companion object {
        const val TAG = "BrowserPageReader"
        const val SETTLE_MS = 500L
    }
}
