package com.novelarrow.reader.playback

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class ServicePlaybackStateCoordinator(
    private val service: NovelAudioPlaybackService,
    private val playerProvider: () -> ExoPlayer?,
    private val mediaSessionProvider: () -> MediaSession?,
    private val acquireWakeLock: () -> Unit,
    private val releaseWakeLock: () -> Unit,
    private val onMetadataUpdated: (MediaMetadata) -> Unit,
    private val forwardingPlayerProvider: () -> AutoForwardingPlayer? = { null },
    private val carConnected: StateFlow<Boolean> = CarConnectionMonitor.isConnected
) {

    companion object {
        internal const val INVISIBLE_MEDIA_TITLE = "\u200B"
    }

    private val TAG = "ServicePlaybackStateCoordinator"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artworkScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var artworkGeneration = 0L
    private var lastAnimationInput: AutoParagraphCardInput? = null
    private var lastAnimationIsPlaying = false
    private var lastAnimationHideTitles = false
    private var lastAnimationDescription: String? = null

    /** The card in the current notification and what it shows. */
    @Volatile
    private var shownCard: RenderedArtwork? = null
    private var shownCardInput: AutoParagraphCardInput? = null

    private val cardAnimation = CardAnimationController(
        context = service,
        scope = artworkScope,
        shownBitmap = { shownCard?.bitmap },
        isCarConnected = { carConnected.value },
        onFrame = { input, frame -> postCard(input, frame, isPlaying = true, hideTitles = true) }
    )

    init {
        AutoParagraphArtworkRenderer.loadFonts(service)
        artworkScope.launch(Dispatchers.Main) { carConnected.collect { cardAnimation.applyConditions() } }
    }

    private var lastAppliedSpeedLabel: String? = null
    private var lastBuiltNotification: Notification? = null

    var currentNovelTitle: String = "BookReader"
        private set
    var currentChapterTitle: String = ""
        private set
    var currentProgressText: String = ""
        private set
    var currentChapterIndex: Int = 0
        private set
    var totalChaptersCount: Int = 0
        private set
    var currentParagraphIndex: Int = 0
        private set
    var totalParagraphsCount: Int = 0
        private set

    var virtualDurationMs: Long = 0L
        private set
    var virtualPositionMs: Long = 0L
        private set

    var isForegroundServiceStarted = false

    /** The next update sends the names of the player buttons again. */
    fun refreshCommandLabels() {
        lastAppliedSpeedLabel = null
    }

    fun updatePlaybackState(
        isPlaying: Boolean,
        novelTitle: String,
        chapterTitle: String,
        paragraphProgress: String,
        chapterIndex: Int = currentChapterIndex,
        totalChapters: Int = totalChaptersCount,
        currentParagraph: Int = currentParagraphIndex,
        totalParagraphs: Int = totalParagraphsCount
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { updatePlaybackState(isPlaying, novelTitle, chapterTitle, paragraphProgress, chapterIndex, totalChapters, currentParagraph, totalParagraphs) }
            return
        }
        currentNovelTitle = novelTitle
        currentChapterTitle = chapterTitle
        currentProgressText = paragraphProgress
        currentChapterIndex = chapterIndex
        totalChaptersCount = totalChapters
        currentParagraphIndex = currentParagraph
        totalParagraphsCount = totalParagraphs

        val paragraphUnitMs = 1_000L
        val safeParas = totalParagraphs.coerceAtLeast(1)
        virtualDurationMs = safeParas.toLong() * paragraphUnitMs
        virtualPositionMs = (currentParagraph.coerceIn(0, safeParas).toLong() * paragraphUnitMs)
            .coerceIn(0L, virtualDurationMs)

        val progress = AudioPlaybackCoordinator.playbackProgressState.value
        val speechRate = AudioPlaybackCoordinator.currentSpeechRate
        val speedLabel = AutoParagraphWindowTimeline.formatSpeedLabel(speechRate)

        if (speedLabel != lastAppliedSpeedLabel) {
            lastAppliedSpeedLabel = speedLabel
            val layout = MediaSessionPlayerDelegate.buildAutoCustomLayout(speechRate)
            mediaSessionProvider()?.let { s ->
                try {
                    s.setCustomLayout(layout)
                    s.setMediaButtonPreferences(layout)
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed updating Auto speed layout: ${e.message}", e)
                }
            }
        }

        val isTtsReading = progress.source != PlaybackSource.AUDIO_FILE &&
            progress.currentParagraphText.isNotBlank()
        val animTheme = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.mediaCardAnimationTheme
            ?: MediaCardAnimationTheme.RAIN_THUNDER
        val (coverBitmap, coverArtworkBytes) = PlaybackNotificationBuilder.getBookCoverArtwork(service)

        val cardInput = if (isTtsReading) {
            AutoParagraphCardInput(
                novelTitle = novelTitle,
                chapterTitle = chapterTitle,
                previousParagraph = progress.previousParagraphText,
                currentParagraph = progress.currentParagraphText,
                nextParagraph = progress.nextParagraphText,
                progressFooter = if (totalParagraphs > 0) "¶ ${currentParagraph + 1}/$totalParagraphs" else paragraphProgress,
                speedLabel = speedLabel,
                animationTheme = animTheme
            )
        } else {
            null
        }
        if (cardInput != lastAnimationInput || !isPlaying) cardAnimation.stop()
        val ready = cardInput?.let(::readyCard)
        // Until the new card is drawn the previous one stays, so the cover does not flash in between.
        val initialCard = ready ?: shownCard?.takeIf { cardInput != null }

        val descriptionText = if (isTtsReading) {
            listOf(
                progress.previousParagraphText.trim(),
                "▶ ${progress.currentParagraphText.trim()}",
                progress.nextParagraphText.trim()
            ).filter { it.isNotBlank() }.joinToString("\n\n")
        } else {
            null
        }

        lastAnimationInput = cardInput
        lastAnimationIsPlaying = isPlaying
        lastAnimationHideTitles = isTtsReading
        lastAnimationDescription = descriptionText

        fun buildMetadata(artworkBytes: ByteArray, description: String?): MediaMetadata =
            buildMediaMetadata(artworkBytes, description, isTtsReading, chapterTitle, novelTitle, paragraphProgress)

        fun buildTimeline(metadata: MediaMetadata): AutoParagraphWindowTimeline? {
            if (!isTtsReading) return null
            return AutoParagraphWindowTimeline.build(
                chapterTitle = chapterTitle,
                novelTitle = novelTitle,
                currentParagraphIndex = currentParagraph,
                totalParagraphs = totalParagraphs,
                previousText = progress.previousParagraphText,
                currentText = progress.currentParagraphText,
                nextText = progress.nextParagraphText,
                speechRate = speechRate,
                currentMediaMetadata = metadata,
                durationMs = virtualDurationMs
            )
        }

        val initialMetadata = buildMetadata(initialCard?.jpegBytes ?: coverArtworkBytes, descriptionText)
        val initialTimeline = buildTimeline(initialMetadata)
        onMetadataUpdated(initialMetadata)

        val exoPlayer = playerProvider()
        try {
            exoPlayer?.setPlaylistMetadata(initialMetadata)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to update playlist metadata on exoPlayer: ${e.message}", e)
        }
        forwardingPlayerProvider()?.notifyPlaybackStateChanged(
            metadata = initialMetadata,
            timeline = initialTimeline,
            isPlaying = isPlaying,
            speechRate = speechRate
        )

        val notification = buildNotification(isPlaying, initialCard?.bitmap ?: coverBitmap, isTtsReading)
        lastBuiltNotification = notification
        val manager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (isPlaying) {
            acquireWakeLock()
            if (exoPlayer?.playbackState == Player.STATE_IDLE) exoPlayer.prepare()
            if (progress.source != PlaybackSource.AUDIO_FILE) {
                try { exoPlayer?.seekTo(virtualPositionMs) } catch (e: Exception) {
                    AppLogger.w(TAG, "Error seeking virtual position: ${e.message}", e)
                }
            }
            if (exoPlayer?.playWhenReady != true) exoPlayer?.playWhenReady = true
            if (exoPlayer?.isPlaying != true) exoPlayer?.play()
            postForegroundOrNotify(manager, notification, allowStartForeground = true)
        } else {
            releaseWakeLock()
            if (progress.source != PlaybackSource.AUDIO_FILE) {
                try { exoPlayer?.seekTo(virtualPositionMs) } catch (e: Exception) {
                    AppLogger.w(TAG, "Error seeking virtual position: ${e.message}", e)
                }
            }
            if (exoPlayer?.playWhenReady != false) exoPlayer?.playWhenReady = false
            if (exoPlayer?.isPlaying == true) exoPlayer.pause()
            postForegroundOrNotify(manager, notification, allowStartForeground = true)
        }

        if (cardInput != null && ready == null) {
            val gen = ++artworkGeneration
            artworkScope.launch {
                val rendered = renderCard(cardInput)
                if (gen != artworkGeneration) return@launch
                mainHandler.post {
                    if (gen != artworkGeneration) return@post
                    val richMetadata = buildMetadata(rendered.jpegBytes, descriptionText)
                    onMetadataUpdated(richMetadata)
                    try { playerProvider()?.setPlaylistMetadata(richMetadata) } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed to update rich playlist metadata: ${e.message}", e)
                    }
                    forwardingPlayerProvider()?.notifyPlaybackStateChanged(
                        metadata = richMetadata,
                        timeline = buildTimeline(richMetadata),
                        isPlaying = isPlaying,
                        speechRate = speechRate
                    )
                    val richNotification = buildNotification(isPlaying, rendered.bitmap, isTtsReading)
                    lastBuiltNotification = richNotification
                    shownCard = rendered
                    shownCardInput = cardInput
                    if (isForegroundServiceStarted) safeNotify(manager, richNotification)
                    cardAnimation.show(cardInput, isPlaying)
                }
            }
        } else {
            artworkGeneration++
            shownCard = ready
            shownCardInput = cardInput
            cardAnimation.show(cardInput, isPlaying)
        }
    }

    private fun buildNotification(
        isPlaying: Boolean,
        coverBitmap: android.graphics.Bitmap?,
        hideTitles: Boolean
    ): Notification = PlaybackNotificationBuilder.buildForegroundNotification(
        context = service,
        novelTitle = currentNovelTitle,
        chapterTitle = currentChapterTitle,
        progressText = currentProgressText,
        isPlaying = isPlaying,
        coverBitmap = coverBitmap,
        mediaSession = mediaSessionProvider(),
        totalParagraphsCount = totalParagraphsCount,
        currentParagraphIndex = currentParagraphIndex,
        hideOverlayTitles = hideTitles
    )

    private fun buildMediaMetadata(
        artworkBytes: ByteArray,
        description: String?,
        hideTitles: Boolean,
        chapterTitle: String = currentChapterTitle,
        novelTitle: String = currentNovelTitle,
        paragraphProgress: String = currentProgressText
    ): MediaMetadata = MediaMetadata.Builder()
        .setTitle(if (hideTitles) INVISIBLE_MEDIA_TITLE else PlaybackNotificationBuilder.shownTitle(chapterTitle, totalParagraphsCount))
        .setArtist(if (hideTitles) "" else novelTitle.ifBlank { AppText.get(R.string.playback_speech) })
        .setAlbumTitle(if (hideTitles) "" else novelTitle.ifBlank { "BookReader" })
        .setDisplayTitle(if (hideTitles) INVISIBLE_MEDIA_TITLE else PlaybackNotificationBuilder.shownTitle(chapterTitle, totalParagraphsCount))
        .setSubtitle(if (hideTitles) "" else paragraphProgress)
        .setDescription(description)
        .setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        .build()

    /** The card for [input] when it exists already; a pause keeps the last animated frame. */
    private fun readyCard(input: AutoParagraphCardInput): RenderedArtwork? =
        shownCard?.takeIf { shownCardInput == input }
            ?: AutoParagraphArtworkRenderer.getCached(input).takeIf { input.animationTheme == MediaCardAnimationTheme.NONE }

    /** A still at the current scene time, so the scene stays visible between paragraphs and while paused. */
    private fun renderCard(input: AutoParagraphCardInput): RenderedArtwork =
        if (input.animationTheme == MediaCardAnimationTheme.NONE) {
            AutoParagraphArtworkRenderer.render(input)
        } else {
            AutoParagraphArtworkRenderer.renderAnimatedFrame(input, cardAnimation.sceneSeconds())
        }

    private fun postCard(input: AutoParagraphCardInput, card: RenderedArtwork, isPlaying: Boolean, hideTitles: Boolean) {
        val metadata = buildMediaMetadata(card.jpegBytes, lastAnimationDescription, hideTitles)
        onMetadataUpdated(metadata)
        forwardingPlayerProvider()?.notifyMetadataOnlyChanged(metadata)
        val notification = buildNotification(isPlaying, card.bitmap, hideTitles)
        lastBuiltNotification = notification
        shownCard = card
        shownCardInput = input
        val manager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (isForegroundServiceStarted) safeNotify(manager, notification)
    }

    fun refreshAnimationTheme() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshAnimationTheme() }
            return
        }
        val newTheme = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.mediaCardAnimationTheme
            ?: MediaCardAnimationTheme.RAIN_THUNDER
        val updatedInput = lastAnimationInput?.copy(animationTheme = newTheme) ?: return
        cardAnimation.stop()
        lastAnimationInput = updatedInput
        val gen = ++artworkGeneration
        val hideTitles = lastAnimationHideTitles
        val playing = lastAnimationIsPlaying
        artworkScope.launch {
            val rendered = renderCard(updatedInput)
            if (gen != artworkGeneration) return@launch
            mainHandler.post {
                if (gen != artworkGeneration) return@post
                postCard(updatedInput, rendered, playing, hideTitles)
                cardAnimation.show(updatedInput, playing)
            }
        }
    }

    fun refreshNotificationIfActive(startInForegroundRequired: Boolean) {
        val notification = lastBuiltNotification ?: run {
            val (coverBitmap, _) = PlaybackNotificationBuilder.getBookCoverArtwork(service)
            buildNotification(AudioPlaybackCoordinator.isPlayingState.value, coverBitmap, lastAnimationHideTitles)
                .also { lastBuiltNotification = it }
        }
        val manager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (startInForegroundRequired && !isForegroundServiceStarted) {
            postForegroundOrNotify(manager, notification, allowStartForeground = true)
        } else if (isForegroundServiceStarted || startInForegroundRequired) {
            safeNotify(manager, notification)
        }
    }

    private fun postForegroundOrNotify(
        manager: NotificationManager,
        notification: Notification,
        allowStartForeground: Boolean
    ) {
        if (allowStartForeground && !isForegroundServiceStarted) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    service.startForeground(
                        NovelAudioPlaybackService.NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    service.startForeground(NovelAudioPlaybackService.NOTIFICATION_ID, notification)
                }
                isForegroundServiceStarted = true
            } catch (e: Exception) {
                AppLogger.w(TAG, "Error starting foreground service: ${e.message}", e)
                safeNotify(manager, notification)
            }
        } else {
            safeNotify(manager, notification)
        }
    }

    private fun safeNotify(manager: NotificationManager, notification: Notification) {
        try {
            manager.notify(NovelAudioPlaybackService.NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error posting notification: ${e.message}", e)
        }
    }

    fun release() {
        cardAnimation.release()
        artworkGeneration++
        artworkScope.cancel()
    }

    fun stopServicePlayback() {
        cardAnimation.stop()
        releaseWakeLock()
        val exoPlayer = playerProvider()
        if (exoPlayer?.isPlaying == true) {
            exoPlayer.pause()
        }
        if (isForegroundServiceStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                service.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                service.stopForeground(true)
            }
            isForegroundServiceStarted = false
        }
        val manager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NovelAudioPlaybackService.NOTIFICATION_ID)
        service.stopSelf()
    }
}
