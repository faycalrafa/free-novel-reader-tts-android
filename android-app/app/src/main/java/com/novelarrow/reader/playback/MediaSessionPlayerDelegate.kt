package com.novelarrow.reader.playback

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.novelarrow.reader.R
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlin.math.abs

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal object MediaSessionPlayerDelegate {

    private const val TAG = "MediaSessionPlayerDelegate"
    const val ACTION_CYCLE_SPEED = "com.novelarrow.reader.CYCLE_SPEED"

    fun createPlayerListener(
        onFocusOrNoisyPause: () -> Unit,
        onAudioFileCompleted: () -> Unit,
        onExoError: (PlaybackException) -> Unit
    ): Player.Listener {
        return object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    when (reason) {
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> {
                            onFocusOrNoisyPause()
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    if (AudioPlaybackCoordinator.playbackProgressState.value.source == PlaybackSource.AUDIO_FILE) {
                        onAudioFileCompleted()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLogger.e(TAG, "ExoPlayer playback error: ${error.message}", error)
                onExoError(error)
                if (AudioPlaybackCoordinator.playbackProgressState.value.source == PlaybackSource.AUDIO_FILE) {
                    onAudioFileCompleted()
                }
            }
        }
    }

    fun createForwardingPlayer(
        context: Context,
        basePlayer: Player,
        currentMetadataProvider: () -> MediaMetadata,
        virtualDurationMsProvider: () -> Long,
        virtualPositionMsProvider: () -> Long,
        onSeekToVirtual: (Long) -> Unit,
        dispatchPlay: () -> Unit,
        dispatchPause: () -> Unit,
        dispatchStop: () -> Unit,
        dispatchNextChap: () -> Unit,
        dispatchPrevChap: () -> Unit,
        isCarOrExternalController: () -> Boolean = { true },
        dispatchSeekToPara: (Int) -> Unit = { AudioPlaybackCoordinator.seekToParagraph(it) },
        dispatchSetSpeed: (Float) -> Unit = { AudioPlaybackCoordinator.updateSpeechRate(it) },
        speechRateProvider: () -> Float = { AudioPlaybackCoordinator.currentSpeechRate },
        dispatchPrepareRestore: () -> Unit = {
            AudioPlaybackCoordinator.restoreLastHearingSession(autoPlay = false)
        }
    ): AutoForwardingPlayer = AutoForwardingPlayer(
        context = context,
        basePlayer = basePlayer,
        currentMetadataProvider = currentMetadataProvider,
        virtualDurationMsProvider = virtualDurationMsProvider,
        virtualPositionMsProvider = virtualPositionMsProvider,
        onSeekToVirtual = onSeekToVirtual,
        dispatchPlay = dispatchPlay,
        dispatchPause = dispatchPause,
        dispatchStop = dispatchStop,
        dispatchNextChap = dispatchNextChap,
        dispatchPrevChap = dispatchPrevChap,
        isCarOrExternalController = isCarOrExternalController,
        dispatchSeekToPara = dispatchSeekToPara,
        dispatchSetSpeed = dispatchSetSpeed,
        speechRateProvider = speechRateProvider,
        dispatchPrepareRestore = dispatchPrepareRestore
    )

    fun buildAvailableSessionCommands(includeLibraryCommands: Boolean = true): SessionCommands {
        val base = if (includeLibraryCommands) {
            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
        } else {
            MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
        }
        return base.buildUpon()
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_PLAY, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_PAUSE, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_PLAY_PAUSE, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_PREV_PARA, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_NEXT_PARA, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_PREV_CHAP, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_NEXT_CHAP, Bundle.EMPTY))
            .add(SessionCommand(NovelAudioPlaybackService.ACTION_STOP, Bundle.EMPTY))
            .add(SessionCommand(ACTION_CYCLE_SPEED, Bundle.EMPTY))
            .build()
    }

    fun resolveSpeedIconRes(rate: Float): Int = when {
        abs(rate - 1.0f) < 0.05f -> R.drawable.ic_auto_speed_1x
        abs(rate - 1.25f) < 0.05f -> R.drawable.ic_auto_speed_125x
        abs(rate - 1.5f) < 0.05f -> R.drawable.ic_auto_speed_15x
        abs(rate - 1.75f) < 0.05f -> R.drawable.ic_auto_speed_175x
        abs(rate - 2.0f) < 0.05f -> R.drawable.ic_auto_speed_2x
        else -> R.drawable.ic_auto_speed
    }

    fun buildAutoCustomLayout(speechRate: Float = 1.0f): List<CommandButton> = listOf(
        CommandButton.Builder()
            .setDisplayName(AutoParagraphWindowTimeline.formatSpeedLabel(speechRate))
            .setIconResId(resolveSpeedIconRes(speechRate))
            .setSessionCommand(SessionCommand(ACTION_CYCLE_SPEED, Bundle.EMPTY))
            .setSlots(
                CommandButton.SLOT_FORWARD_SECONDARY,
                CommandButton.SLOT_BACK_SECONDARY,
                CommandButton.SLOT_OVERFLOW
            )
            .build(),
        CommandButton.Builder()
            .setDisplayName(AppText.get(R.string.playback_command_back))
            .setIconResId(android.R.drawable.ic_media_rew)
            .setSessionCommand(SessionCommand(NovelAudioPlaybackService.ACTION_PREV_PARA, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder()
            .setDisplayName(AppText.get(R.string.playback_command_forward))
            .setIconResId(android.R.drawable.ic_media_ff)
            .setSessionCommand(SessionCommand(NovelAudioPlaybackService.ACTION_NEXT_PARA, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
    )

    fun buildSessionExtras(): Bundle = Bundle().apply {
        putInt(
            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        )
        putInt(
            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        )
        putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, true)
        putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, true)
    }

    fun handleCustomAction(
        action: String,
        dispatchPlay: () -> Unit,
        dispatchPause: () -> Unit,
        dispatchPrevPara: () -> Unit,
        dispatchNextPara: () -> Unit,
        dispatchPrevChap: () -> Unit,
        dispatchNextChap: () -> Unit,
        dispatchStop: () -> Unit,
        dispatchCycleSpeed: () -> Unit = { AudioPlaybackCoordinator.cycleSpeechRate() },
        isPlayingProvider: () -> Boolean = { AudioPlaybackCoordinator.isPlayingState.value }
    ): Boolean = when (action) {
        NovelAudioPlaybackService.ACTION_PLAY -> { dispatchPlay(); true }
        NovelAudioPlaybackService.ACTION_PAUSE -> { dispatchPause(); true }
        NovelAudioPlaybackService.ACTION_PLAY_PAUSE -> {
            if (isPlayingProvider()) dispatchPause() else dispatchPlay()
            true
        }
        NovelAudioPlaybackService.ACTION_PREV_PARA -> { dispatchPrevPara(); true }
        NovelAudioPlaybackService.ACTION_NEXT_PARA -> { dispatchNextPara(); true }
        NovelAudioPlaybackService.ACTION_PREV_CHAP -> { dispatchPrevChap(); true }
        NovelAudioPlaybackService.ACTION_NEXT_CHAP -> { dispatchNextChap(); true }
        NovelAudioPlaybackService.ACTION_STOP -> { dispatchStop(); true }
        ACTION_CYCLE_SPEED -> { dispatchCycleSpeed(); true }
        else -> false
    }

    fun dispatchCustomAction(
        action: String,
        dispatchPlay: () -> Unit,
        dispatchPause: () -> Unit,
        dispatchPrevPara: () -> Unit,
        dispatchNextPara: () -> Unit,
        dispatchPrevChap: () -> Unit,
        dispatchNextChap: () -> Unit,
        dispatchStop: () -> Unit,
        dispatchCycleSpeed: () -> Unit = { AudioPlaybackCoordinator.cycleSpeechRate() },
        isPlayingProvider: () -> Boolean = { AudioPlaybackCoordinator.isPlayingState.value }
    ): Boolean = handleCustomAction(
        action = action,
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

    fun handleMediaButtonEvent(context: Context, intent: Intent): Boolean {
        val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, android.view.KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
        if (keyEvent != null) {
            val hwSettings = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.hardwareButtonSettings
            if (hwSettings != null && hwSettings.enabled) {
                if (HardwareButtonCoordinator.handleActivityKeyEvent(context, keyEvent, hwSettings)) {
                    return true
                }
            }
        }
        return false
    }

    fun createSessionCallback(
        context: Context,
        dispatchPlay: () -> Unit,
        dispatchPause: () -> Unit,
        dispatchPrevPara: () -> Unit,
        dispatchNextPara: () -> Unit,
        dispatchPrevChap: () -> Unit,
        dispatchNextChap: () -> Unit,
        dispatchStop: () -> Unit
    ): MediaSession.Callback {
        return object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(buildAvailableSessionCommands(includeLibraryCommands = false))
                    .build()
            }

            override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent
            ): Boolean {
                if (handleMediaButtonEvent(context, intent)) {
                    return true
                }
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }

            override fun onCustomCommand(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                handleCustomAction(
                    action = customCommand.customAction,
                    dispatchPlay = dispatchPlay,
                    dispatchPause = dispatchPause,
                    dispatchPrevPara = dispatchPrevPara,
                    dispatchNextPara = dispatchNextPara,
                    dispatchPrevChap = dispatchPrevChap,
                    dispatchNextChap = dispatchNextChap,
                    dispatchStop = dispatchStop
                )
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }
    }
}
