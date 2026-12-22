package com.novelarrow.reader.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaConstants
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class AutoParagraphTimelineIntegrationTest {

    private fun recordingBasePlayer(recordedCalls: MutableList<String>): Player {
        val looper = Looper.getMainLooper()
        return Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            recordedCalls.add(method.name)
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Float::class.javaPrimitiveType -> 1.0f
                Looper::class.java -> looper
                PlaybackParameters::class.java -> PlaybackParameters.DEFAULT
                Player.Commands::class.java -> Player.Commands.EMPTY
                MediaMetadata::class.java -> MediaMetadata.EMPTY
                else -> null
            }
        } as Player
    }

    private fun createPlayer(
        basePlayer: Player,
        onSeekToVirtual: (Long) -> Unit = {},
        dispatchSeekToPara: (Int) -> Unit = {},
        dispatchSetSpeed: (Float) -> Unit = {},
        speechRateProvider: () -> Float = { 1.0f }
    ): AutoForwardingPlayer {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return AutoForwardingPlayer(
            context = context,
            basePlayer = basePlayer,
            currentMetadataProvider = { MediaMetadata.EMPTY },
            virtualDurationMsProvider = { 10_000L },
            virtualPositionMsProvider = { 2_000L },
            onSeekToVirtual = onSeekToVirtual,
            dispatchPlay = {},
            dispatchPause = {},
            dispatchStop = {},
            dispatchNextChap = {},
            dispatchPrevChap = {},
            dispatchSeekToPara = dispatchSeekToPara,
            dispatchSetSpeed = dispatchSetSpeed,
            speechRateProvider = speechRateProvider,
            sourceProvider = { PlaybackSource.READER },
            isPlayingProvider = { true }
        )
    }

    @Test
    fun urilessPlaylistMutations_areBlockedWithoutForwarding() {
        val recordedCalls = mutableListOf<String>()
        val forwarding = createPlayer(recordingBasePlayer(recordedCalls))
        val uriLessItem = MediaItem.Builder()
            .setMediaId("novel_1:chapter_2")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Chapter 2").build())
            .build()

        recordedCalls.clear()
        forwarding.setMediaItems(mutableListOf(uriLessItem))
        forwarding.addMediaItems(mutableListOf(uriLessItem))
        forwarding.clearMediaItems()

        assertTrue(
            "Playlist mutations must not reach base player, got: $recordedCalls",
            recordedCalls.none { it == "setMediaItems" || it == "addMediaItems" || it == "clearMediaItems" }
        )
    }

    @Test
    fun paragraphWindowTimeline_handlesMiddleStartAndEnd() {
        val meta = MediaMetadata.Builder().setTitle("Chapter 1").build()

        val middle = AutoParagraphWindowTimeline.build(
            chapterTitle = "Chapter 1",
            novelTitle = "Novel A",
            currentParagraphIndex = 3,
            totalParagraphs = 10,
            previousText = "Prev para",
            currentText = "Current para",
            nextText = "Next para",
            speechRate = 1.0f,
            currentMediaMetadata = meta,
            durationMs = 10_000L
        )
        assertNotNull(middle)
        assertEquals(3, middle!!.entries.size)
        assertEquals(1, middle.activeWindowIndex)
        assertEquals(2, middle.paragraphIndexForWindow(0))
        assertEquals(3, middle.paragraphIndexForWindow(1))
        assertEquals(4, middle.paragraphIndexForWindow(2))

        val start = AutoParagraphWindowTimeline.build(
            chapterTitle = "Chapter 1",
            novelTitle = "Novel A",
            currentParagraphIndex = 0,
            totalParagraphs = 10,
            previousText = "",
            currentText = "First para",
            nextText = "Second para",
            speechRate = 1.0f,
            currentMediaMetadata = meta,
            durationMs = 10_000L
        )
        assertNotNull(start)
        assertEquals(2, start!!.entries.size)
        assertEquals(0, start.activeWindowIndex)
        assertEquals(0, start.paragraphIndexForWindow(0))
        assertEquals(1, start.paragraphIndexForWindow(1))

        val end = AutoParagraphWindowTimeline.build(
            chapterTitle = "Chapter 1",
            novelTitle = "Novel A",
            currentParagraphIndex = 9,
            totalParagraphs = 10,
            previousText = "Ninth para",
            currentText = "Tenth para",
            nextText = "",
            speechRate = 1.0f,
            currentMediaMetadata = meta,
            durationMs = 10_000L
        )
        assertNotNull(end)
        assertEquals(2, end!!.entries.size)
        assertEquals(1, end.activeWindowIndex)
        assertEquals(8, end.paragraphIndexForWindow(0))
        assertEquals(9, end.paragraphIndexForWindow(1))
    }

    @Test
    fun queueSeekTo_dispatchesNeighborParagraphOrVirtualSeek() {
        val currentIdx = 5
        val dispatchedParas = mutableListOf<Int>()
        val virtualSeeks = mutableListOf<Long>()
        val forwarding = createPlayer(
            basePlayer = recordingBasePlayer(mutableListOf()),
            onSeekToVirtual = { virtualSeeks.add(it) },
            dispatchSeekToPara = { dispatchedParas.add(it) }
        )
        val timeline = AutoParagraphWindowTimeline.build(
            chapterTitle = "Chapter 5",
            novelTitle = "Novel B",
            currentParagraphIndex = currentIdx,
            totalParagraphs = 12,
            previousText = "Prev",
            currentText = "Current",
            nextText = "Next",
            speechRate = 1.0f,
            currentMediaMetadata = MediaMetadata.EMPTY,
            durationMs = 12_000L
        )
        forwarding.updateParagraphTimeline(timeline)

        forwarding.seekTo(0, 0L)
        forwarding.seekTo(2, 0L)
        forwarding.seekTo(1, 5_000L)

        assertEquals(listOf(currentIdx - 1, currentIdx + 1), dispatchedParas)
        assertEquals(listOf(5_000L), virtualSeeks)
    }

    @Test
    fun speedControl_dispatchesRateAndUpdatesCustomLayoutButton() {
        var appliedRate = 1.0f
        val forwarding = createPlayer(
            basePlayer = recordingBasePlayer(mutableListOf()),
            dispatchSetSpeed = { appliedRate = it },
            speechRateProvider = { appliedRate }
        )

        forwarding.setPlaybackSpeed(1.75f)
        assertEquals(1.75f, appliedRate, 0.001f)

        val layout = MediaSessionPlayerDelegate.buildAutoCustomLayout(1.75f)
        assertTrue(layout.isNotEmpty())
        val speedButton = layout[0]
        assertEquals("1.75x", speedButton.displayName.toString())
        assertEquals(R.drawable.ic_auto_speed_175x, speedButton.iconResId)
        assertTrue(speedButton.slots.contains(CommandButton.SLOT_FORWARD_SECONDARY))
    }

    @Test
    fun buildSessionExtras_setsListContentStylesAndReservesSeekSlots() {
        val extras = MediaSessionPlayerDelegate.buildSessionExtras()
        assertEquals(
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
            extras.getInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE)
        )
        assertEquals(
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
            extras.getInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE)
        )
        assertTrue(extras.getBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT))
        assertTrue(extras.getBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV))
    }

    @Test
    fun basePlayerTimelineCallback_forwardsParagraphTimelineWithConsistentIndex() {
        val looper = Looper.getMainLooper()
        var capturedListener: Player.Listener? = null
        val basePlayer = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, args ->
            if (method.name == "addListener" && args != null && args.isNotEmpty()) {
                capturedListener = args[0] as Player.Listener
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Float::class.javaPrimitiveType -> 1.0f
                Looper::class.java -> looper
                PlaybackParameters::class.java -> PlaybackParameters.DEFAULT
                Player.Commands::class.java -> Player.Commands.EMPTY
                MediaMetadata::class.java -> MediaMetadata.EMPTY
                Timeline::class.java -> Timeline.EMPTY
                else -> null
            }
        } as Player

        val forwarding = createPlayer(basePlayer)
        var receivedTimeline: Timeline? = null
        var discontinuityCalled = false
        val delegate = object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                receivedTimeline = timeline
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                discontinuityCalled = true
            }
        }

        forwarding.addListener(delegate)
        assertNotNull(capturedListener)

        val timeline = AutoParagraphWindowTimeline.build(
            chapterTitle = "Chapter 1",
            novelTitle = "Novel A",
            currentParagraphIndex = 3,
            totalParagraphs = 10,
            previousText = "Prev para",
            currentText = "Current para",
            nextText = "Next para",
            speechRate = 1.0f,
            currentMediaMetadata = MediaMetadata.EMPTY,
            durationMs = 10_000L
        )
        assertNotNull(timeline)
        forwarding.updateParagraphTimeline(timeline)

        capturedListener!!.onTimelineChanged(Timeline.EMPTY, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
        val pos = Player.PositionInfo(
            null, 0, null, null, 0, 0L, 0L, C.INDEX_UNSET, C.INDEX_UNSET
        )
        capturedListener!!.onPositionDiscontinuity(pos, pos, Player.DISCONTINUITY_REASON_AUTO_TRANSITION)

        assertNotNull(receivedTimeline)
        assertEquals(3, receivedTimeline!!.windowCount)
        assertTrue(
            "Expected currentMediaItemIndex (${forwarding.currentMediaItemIndex}) < windowCount (${receivedTimeline!!.windowCount})",
            forwarding.currentMediaItemIndex < receivedTimeline!!.windowCount
        )
        assertFalse(discontinuityCalled)
    }

    @Test
    fun notifyMetadataOnlyChanged_emitsMetadataWithoutTimelineChanged() {
        val forwarding = createPlayer(recordingBasePlayer(mutableListOf()))
        var mediaMetaCount = 0
        var playlistMetaCount = 0
        var timelineCount = 0
        var receivedMediaMeta: MediaMetadata? = null
        var receivedPlaylistMeta: MediaMetadata? = null

        val listener = object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                mediaMetaCount++
                receivedMediaMeta = mediaMetadata
            }

            override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) {
                playlistMetaCount++
                receivedPlaylistMeta = mediaMetadata
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                timelineCount++
            }
        }

        forwarding.addListener(listener)
        val newMeta = MediaMetadata.Builder().setTitle("Updated Frame").build()
        forwarding.notifyMetadataOnlyChanged(newMeta)

        assertEquals(1, mediaMetaCount)
        assertEquals(1, playlistMetaCount)
        assertEquals(newMeta, receivedMediaMeta)
        assertEquals(newMeta, receivedPlaylistMeta)
        assertEquals(0, timelineCount)
    }

    @Test
    fun coordinatorVoiceEngine_skipsRedundantDefaultVoiceReset() {
        assertTrue(CoordinatorVoiceEngine.shouldApplyVoice(hasApplied = false, last = null, next = null))
        assertFalse(CoordinatorVoiceEngine.shouldApplyVoice(hasApplied = true, last = null, next = null))
        assertTrue(CoordinatorVoiceEngine.shouldApplyVoice(hasApplied = true, last = null, next = "en-us-x-sfg-local"))
        assertFalse(
            CoordinatorVoiceEngine.shouldApplyVoice(
                hasApplied = true,
                last = "en-us-x-sfg-local",
                next = "en-us-x-sfg-local"
            )
        )
        // Resetting hasApplied = false (e.g. after stopVoicePreview or engine switch) re-applies voice.
        assertTrue(CoordinatorVoiceEngine.shouldApplyVoice(hasApplied = false, last = null, next = null))
        assertTrue(
            CoordinatorVoiceEngine.shouldApplyVoice(
                hasApplied = false,
                last = "en-us-x-sfg-local",
                next = "en-us-x-sfg-local"
            )
        )
    }
}
