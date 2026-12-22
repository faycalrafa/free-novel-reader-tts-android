package com.novelarrow.reader.playback

import androidx.media3.common.AudioAttributes
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class AutoForwardingListener(
    private val owner: AutoForwardingPlayer,
    private val delegate: Player.Listener
) : Player.Listener {

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        val effective = if (owner.isUsingParagraphTimeline()) owner.currentTimeline else timeline
        delegate.onTimelineChanged(effective, reason)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val effective = if (owner.isUsingParagraphTimeline()) owner.currentMediaItem else mediaItem
        delegate.onMediaItemTransition(effective, reason)
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (owner.isUsingParagraphTimeline()) return
        delegate.onPositionDiscontinuity(oldPosition, newPosition, reason)
    }

    override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
        val effective = if (!owner.isAudioFileSource()) owner.mediaMetadata else mediaMetadata
        delegate.onMediaMetadataChanged(effective)
    }

    override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) {
        val effective = if (!owner.isAudioFileSource()) owner.mediaMetadata else mediaMetadata
        delegate.onPlaylistMetadataChanged(effective)
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        val effective = if (!owner.isAudioFileSource()) owner.playbackParameters else playbackParameters
        delegate.onPlaybackParametersChanged(effective)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        delegate.onEvents(owner, events)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        delegate.onPlaybackStateChanged(playbackState)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        delegate.onPlayWhenReadyChanged(playWhenReady, reason)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        delegate.onIsPlayingChanged(isPlaying)
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        delegate.onRepeatModeChanged(repeatMode)
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        delegate.onShuffleModeEnabledChanged(shuffleModeEnabled)
    }

    override fun onPlayerError(error: PlaybackException) {
        delegate.onPlayerError(error)
    }

    override fun onPlayerErrorChanged(error: PlaybackException?) {
        delegate.onPlayerErrorChanged(error)
    }

    override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
        delegate.onAvailableCommandsChanged(availableCommands)
    }

    override fun onAudioAttributesChanged(audioAttributes: AudioAttributes) {
        delegate.onAudioAttributesChanged(audioAttributes)
    }

    override fun onVolumeChanged(volume: Float) {
        delegate.onVolumeChanged(volume)
    }

    override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
        delegate.onDeviceInfoChanged(deviceInfo)
    }

    override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
        delegate.onDeviceVolumeChanged(volume, muted)
    }

    override fun onIsLoadingChanged(isLoading: Boolean) {
        delegate.onIsLoadingChanged(isLoading)
    }

    override fun onRenderedFirstFrame() {
        delegate.onRenderedFirstFrame()
    }
}
