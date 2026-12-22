package com.novelarrow.reader.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.novelarrow.reader.data.model.HardwareButtonSettings
import com.novelarrow.reader.util.AppLogger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class AutoForwardingPlayer(
    private val context: Context,
    private val basePlayer: Player,
    private val currentMetadataProvider: () -> MediaMetadata,
    private val virtualDurationMsProvider: () -> Long,
    private val virtualPositionMsProvider: () -> Long,
    private val onSeekToVirtual: (Long) -> Unit,
    private val dispatchPlay: () -> Unit,
    private val dispatchPause: () -> Unit,
    private val dispatchStop: () -> Unit,
    private val dispatchNextChap: () -> Unit,
    private val dispatchPrevChap: () -> Unit,
    private val isCarOrExternalController: () -> Boolean = { true },
    private val dispatchSeekToPara: (Int) -> Unit = { AudioPlaybackCoordinator.seekToParagraph(it) },
    private val dispatchSetSpeed: (Float) -> Unit = { AudioPlaybackCoordinator.updateSpeechRate(it) },
    private val speechRateProvider: () -> Float = { AudioPlaybackCoordinator.currentSpeechRate },
    private val dispatchPrepareRestore: () -> Unit = {
        AudioPlaybackCoordinator.restoreLastHearingSession(autoPlay = false)
    },
    private val sourceProvider: () -> PlaybackSource = {
        AudioPlaybackCoordinator.playbackProgressState.value.source
    },
    private val isPlayingProvider: () -> Boolean = {
        AudioPlaybackCoordinator.isPlayingState.value
    }
) : ForwardingPlayer(basePlayer) {

    companion object {
        private const val TAG = "AutoForwardingPlayer"
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 3.0f
    }

    private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()
    private val listenerWrappers = ConcurrentHashMap<Player.Listener, AutoForwardingListener>()

    @Volatile
    private var paragraphTimeline: AutoParagraphWindowTimeline? = null

    private fun isAudioFile(): Boolean = sourceProvider() == PlaybackSource.AUDIO_FILE

    internal fun isAudioFileSource(): Boolean = isAudioFile()

    internal fun isUsingParagraphTimeline(): Boolean = !isAudioFile() && paragraphTimeline != null

    internal fun notifyMetadataOnlyChanged(metadata: MediaMetadata) {
        for (listener in sessionListeners) {
            try {
                listener.onMediaMetadataChanged(metadata)
                listener.onPlaylistMetadataChanged(metadata)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Metadata listener notification failed: ${e.message}", e)
            }
        }
    }

    private fun clampedIndex(raw: Int): Int {
        val tl = currentTimeline
        return if (tl.isEmpty) 0 else raw.coerceIn(0, tl.windowCount - 1)
    }

    override fun addListener(listener: Player.Listener) {
        sessionListeners.add(listener)
        val wrapper = listenerWrappers.computeIfAbsent(listener) { AutoForwardingListener(this, it) }
        basePlayer.addListener(wrapper)
    }

    override fun removeListener(listener: Player.Listener) {
        sessionListeners.remove(listener)
        val wrapper = listenerWrappers.remove(listener)
        if (wrapper != null) {
            basePlayer.removeListener(wrapper)
        }
    }

    fun updateParagraphTimeline(timeline: AutoParagraphWindowTimeline?) {
        paragraphTimeline = timeline
    }

    fun notifyPlaybackStateChanged(
        metadata: MediaMetadata,
        timeline: AutoParagraphWindowTimeline?,
        isPlaying: Boolean,
        speechRate: Float
    ) {
        paragraphTimeline = timeline
        val activeTimeline = currentTimeline
        val activeMediaItem = currentMediaItem
        val params = PlaybackParameters(speechRate.coerceIn(MIN_SPEED, MAX_SPEED))
        for (listener in sessionListeners) {
            try {
                listener.onTimelineChanged(activeTimeline, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
                listener.onMediaItemTransition(activeMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                listener.onMediaMetadataChanged(metadata)
                listener.onPlaylistMetadataChanged(metadata)
                listener.onIsPlayingChanged(isPlaying)
                listener.onPlaybackParametersChanged(params)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Listener notification failed: ${e.message}", e)
            }
        }
    }

    // Playlist mutation guards: prevent URI-less TTS MediaItems from crashing DefaultMediaSourceFactory
    override fun setMediaItem(mediaItem: MediaItem) {
        AppLogger.d(TAG, "Blocked setMediaItem(id=${mediaItem.mediaId}) on TTS forwarding player")
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        AppLogger.d(TAG, "Blocked setMediaItem(id=${mediaItem.mediaId}, pos=$startPositionMs)")
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        AppLogger.d(TAG, "Blocked setMediaItem(id=${mediaItem.mediaId}, reset=$resetPosition)")
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
        AppLogger.d(TAG, "Blocked setMediaItems(count=${mediaItems.size})")
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
        AppLogger.d(TAG, "Blocked setMediaItems(count=${mediaItems.size}, reset=$resetPosition)")
    }

    override fun setMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ) {
        AppLogger.d(TAG, "Blocked setMediaItems(count=${mediaItems.size}, start=$startIndex, pos=$startPositionMs)")
    }

    override fun addMediaItem(mediaItem: MediaItem) {
        AppLogger.d(TAG, "Blocked addMediaItem(id=${mediaItem.mediaId})")
    }

    override fun addMediaItem(index: Int, mediaItem: MediaItem) {
        AppLogger.d(TAG, "Blocked addMediaItem(index=$index, id=${mediaItem.mediaId})")
    }

    override fun addMediaItems(mediaItems: MutableList<MediaItem>) {
        AppLogger.d(TAG, "Blocked addMediaItems(count=${mediaItems.size})")
    }

    override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) {
        AppLogger.d(TAG, "Blocked addMediaItems(index=$index, count=${mediaItems.size})")
    }

    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) {
        AppLogger.d(TAG, "Blocked replaceMediaItem(index=$index, id=${mediaItem.mediaId})")
    }

    override fun replaceMediaItems(
        fromIndex: Int,
        toIndex: Int,
        mediaItems: MutableList<MediaItem>
    ) {
        AppLogger.d(TAG, "Blocked replaceMediaItems($fromIndex..$toIndex, count=${mediaItems.size})")
    }

    override fun removeMediaItem(index: Int) {
        AppLogger.d(TAG, "Blocked removeMediaItem(index=$index)")
    }

    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        AppLogger.d(TAG, "Blocked removeMediaItems($fromIndex..$toIndex)")
    }

    override fun clearMediaItems() {
        AppLogger.d(TAG, "Blocked clearMediaItems()")
    }

    override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
        AppLogger.d(TAG, "Blocked moveMediaItem($currentIndex -> $newIndex)")
    }

    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        AppLogger.d(TAG, "Blocked moveMediaItems($fromIndex..$toIndex -> $newIndex)")
    }

    // Timeline & queue overrides for active TTS paragraph window
    override fun getCurrentTimeline(): Timeline {
        val tl = paragraphTimeline
        return if (!isAudioFile() && tl != null) tl else super.getCurrentTimeline()
    }

    override fun getCurrentMediaItemIndex(): Int {
        val tl = paragraphTimeline
        val raw = if (!isAudioFile() && tl != null) tl.activeWindowIndex else super.getCurrentMediaItemIndex()
        return clampedIndex(raw)
    }

    @Suppress("DEPRECATION")
    override fun getCurrentWindowIndex(): Int {
        val tl = paragraphTimeline
        val raw = if (!isAudioFile() && tl != null) tl.activeWindowIndex else super.getCurrentWindowIndex()
        return clampedIndex(raw)
    }

    override fun getCurrentPeriodIndex(): Int {
        val tl = paragraphTimeline
        val raw = if (!isAudioFile() && tl != null) tl.activeWindowIndex else super.getCurrentPeriodIndex()
        return clampedIndex(raw)
    }

    override fun getMediaItemCount(): Int {
        val tl = paragraphTimeline
        return if (!isAudioFile() && tl != null) tl.entries.size else super.getMediaItemCount()
    }

    override fun getMediaItemAt(index: Int): MediaItem {
        val tl = paragraphTimeline
        if (!isAudioFile() && tl != null && index in tl.entries.indices) {
            return tl.entries[index].mediaItem
        }
        return super.getMediaItemAt(index)
    }

    override fun getCurrentMediaItem(): MediaItem? {
        val tl = paragraphTimeline
        if (!isAudioFile() && tl != null) {
            return tl.entries.getOrNull(tl.activeWindowIndex)?.mediaItem
        }
        return MediaItem.Builder()
            .setMediaId("novel_tts_item")
            .setMediaMetadata(currentMetadataProvider())
            .build()
    }

    override fun getNextMediaItemIndex(): Int {
        val tl = paragraphTimeline
        if (!isAudioFile() && tl != null) {
            val next = tl.activeWindowIndex + 1
            return if (next in tl.entries.indices) next else C.INDEX_UNSET
        }
        return super.getNextMediaItemIndex()
    }

    override fun getPreviousMediaItemIndex(): Int {
        val tl = paragraphTimeline
        if (!isAudioFile() && tl != null) {
            val prev = tl.activeWindowIndex - 1
            return if (prev in tl.entries.indices) prev else C.INDEX_UNSET
        }
        return super.getPreviousMediaItemIndex()
    }

    override fun isPlaying(): Boolean = if (isAudioFile()) basePlayer.isPlaying else isPlayingProvider()

    override fun getPlayWhenReady(): Boolean = if (isAudioFile()) basePlayer.playWhenReady else isPlayingProvider()

    override fun getPlaybackState(): Int = if (isAudioFile()) {
        super.getPlaybackState()
    } else if (isPlayingProvider()) {
        Player.STATE_READY
    } else {
        super.getPlaybackState()
    }

    override fun hasNextMediaItem(): Boolean = true
    override fun hasPreviousMediaItem(): Boolean = true

    override fun prepare() {
        try {
            if (sourceProvider() == PlaybackSource.NONE) {
                dispatchPrepareRestore()
            }
            super.prepare()
        } catch (e: Exception) {
            AppLogger.w(TAG, "prepare() failed safely: ${e.message}", e)
        }
    }

    override fun play() {
        try {
            super.play()
        } catch (e: Exception) {
            AppLogger.w(TAG, "basePlayer.play() failed safely: ${e.message}", e)
        }
        dispatchPlay()
    }

    override fun pause() {
        try {
            super.pause()
        } catch (e: Exception) {
            AppLogger.w(TAG, "basePlayer.pause() failed safely: ${e.message}", e)
        }
        dispatchPause()
    }

    override fun stop() {
        try {
            super.stop()
        } catch (e: Exception) {
            AppLogger.w(TAG, "basePlayer.stop() failed safely: ${e.message}", e)
        }
        dispatchStop()
    }

    override fun seekToNext() = dispatchNextChap()
    override fun seekToPrevious() = dispatchPrevChap()
    override fun seekToNextMediaItem() = dispatchNextChap()
    override fun seekToPreviousMediaItem() = dispatchPrevChap()
    override fun seekForward() = dispatchNextChap()
    override fun seekBack() = dispatchPrevChap()

    override fun getDuration(): Long = if (isAudioFile()) {
        super.getDuration()
    } else {
        val vDur = virtualDurationMsProvider()
        if (vDur > 0) vDur else super.getDuration()
    }

    override fun getCurrentPosition(): Long = if (isAudioFile()) {
        super.getCurrentPosition()
    } else {
        val vDur = virtualDurationMsProvider()
        if (vDur > 0) virtualPositionMsProvider() else super.getCurrentPosition()
    }

    override fun seekTo(positionMs: Long) {
        try {
            if (isAudioFile()) super.seekTo(positionMs) else onSeekToVirtual(positionMs)
        } catch (e: Exception) {
            AppLogger.w(TAG, "seekTo($positionMs) failed safely: ${e.message}", e)
        }
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        try {
            if (isAudioFile()) {
                super.seekTo(mediaItemIndex, positionMs)
                return
            }
            val tl = paragraphTimeline
            if (tl != null && mediaItemIndex != tl.activeWindowIndex) {
                val targetPara = tl.paragraphIndexForWindow(mediaItemIndex)
                if (targetPara != null) {
                    dispatchSeekToPara(targetPara)
                    return
                }
            }
            onSeekToVirtual(positionMs)
        } catch (e: Exception) {
            AppLogger.w(TAG, "seekTo($mediaItemIndex, $positionMs) failed safely: ${e.message}", e)
        }
    }

    override fun getPlaybackParameters(): PlaybackParameters {
        return if (isAudioFile()) {
            super.getPlaybackParameters()
        } else {
            PlaybackParameters(speechRateProvider().coerceIn(MIN_SPEED, MAX_SPEED))
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (isAudioFile()) {
            try {
                super.setPlaybackParameters(PlaybackParameters(clamped))
            } catch (e: Exception) {
                AppLogger.w(TAG, "setPlaybackSpeed($clamped) failed safely: ${e.message}", e)
            }
        }
        dispatchSetSpeed(clamped)
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        val clamped = playbackParameters.speed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (isAudioFile()) {
            try {
                super.setPlaybackParameters(playbackParameters.withSpeed(clamped))
            } catch (e: Exception) {
                AppLogger.w(TAG, "setPlaybackParameters($clamped) failed safely: ${e.message}", e)
            }
        }
        dispatchSetSpeed(clamped)
    }

    override fun isCurrentMediaItemSeekable(): Boolean = true
    override fun isCurrentMediaItemDynamic(): Boolean = false

    override fun getDeviceInfo(): DeviceInfo {
        if (isCarOrExternalController()) {
            return super.getDeviceInfo()
        }
        val hwSettings = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.hardwareButtonSettings
        if (hwSettings != null && hwSettings.enabled) {
            return DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
                .setMinVolume(0)
                .setMaxVolume(15)
                .build()
        }
        return super.getDeviceInfo()
    }

    @Suppress("DEPRECATION")
    override fun increaseDeviceVolume() {
        val hwSettings = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.hardwareButtonSettings
            ?: HardwareButtonSettings()
        HardwareButtonCoordinator.onDeviceVolumeAdjusted(context, isUp = true, hwSettings)
    }

    override fun increaseDeviceVolume(flags: Int) {
        increaseDeviceVolume()
    }

    @Suppress("DEPRECATION")
    override fun decreaseDeviceVolume() {
        val hwSettings = AudioPlaybackCoordinator.settingsRepository?.getSettings()?.hardwareButtonSettings
            ?: HardwareButtonSettings()
        HardwareButtonCoordinator.onDeviceVolumeAdjusted(context, isUp = false, hwSettings)
    }

    override fun decreaseDeviceVolume(flags: Int) {
        decreaseDeviceVolume()
    }

    override fun getAvailableCommands(): Player.Commands {
        return super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_FORWARD)
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
            .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
            .add(Player.COMMAND_SET_SPEED_AND_PITCH)
            .add(Player.COMMAND_GET_TIMELINE)
            .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_GET_METADATA)
            .add(Player.COMMAND_ADJUST_DEVICE_VOLUME)
            .add(Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS)
            .add(Player.COMMAND_SET_DEVICE_VOLUME)
            .add(Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS)
            .add(Player.COMMAND_STOP)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean {
        return when (command) {
            Player.COMMAND_PLAY_PAUSE,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_FORWARD,
            Player.COMMAND_SEEK_BACK,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
            Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SET_SPEED_AND_PITCH,
            Player.COMMAND_GET_TIMELINE,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
            Player.COMMAND_GET_METADATA,
            Player.COMMAND_ADJUST_DEVICE_VOLUME,
            Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
            Player.COMMAND_SET_DEVICE_VOLUME,
            Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
            Player.COMMAND_STOP -> true
            else -> super.isCommandAvailable(command)
        }
    }

    override fun getMediaMetadata(): MediaMetadata = currentMetadataProvider()
    override fun getPlaylistMetadata(): MediaMetadata = currentMetadataProvider()
}
