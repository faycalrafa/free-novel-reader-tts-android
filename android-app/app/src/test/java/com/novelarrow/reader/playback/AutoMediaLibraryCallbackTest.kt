package com.novelarrow.reader.playback

import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AutoMediaLibraryCallbackTest {

    @Test
    fun customCommands_includeParagraphStepAndSpeedCycle() {
        val commands = MediaSessionPlayerDelegate.buildAvailableSessionCommands(includeLibraryCommands = true)
        val actions = commands.commands.map { it.customAction }.toSet()

        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_PREV_PARA))
        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_NEXT_PARA))
        assertTrue(actions.contains(MediaSessionPlayerDelegate.ACTION_CYCLE_SPEED))
        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_PLAY))
        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_PAUSE))
        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_STOP))
        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_PREV_CHAP))
        assertTrue(actions.contains(NovelAudioPlaybackService.ACTION_NEXT_CHAP))

        val layout = MediaSessionPlayerDelegate.buildAutoCustomLayout()
        assertEquals(3, layout.size)
        assertEquals(MediaSessionPlayerDelegate.ACTION_CYCLE_SPEED, layout[0].sessionCommand?.customAction)
        assertEquals("1.0x", layout[0].displayName.toString())
        assertTrue(layout[0].slots.contains(CommandButton.SLOT_FORWARD_SECONDARY))
        assertEquals(NovelAudioPlaybackService.ACTION_PREV_PARA, layout[1].sessionCommand?.customAction)
        assertTrue(layout[1].slots.contains(CommandButton.SLOT_OVERFLOW))
        assertEquals(NovelAudioPlaybackService.ACTION_NEXT_PARA, layout[2].sessionCommand?.customAction)
        assertTrue(layout[2].slots.contains(CommandButton.SLOT_OVERFLOW))
    }

    @Test
    fun parseSpeedAction_cyclesExpectedRates() {
        val rates = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        var rateIndex = 0
        val observed = mutableListOf<Float>()

        repeat(rates.size) {
            val handled = MediaSessionPlayerDelegate.handleCustomAction(
                action = MediaSessionPlayerDelegate.ACTION_CYCLE_SPEED,
                dispatchPlay = {},
                dispatchPause = {},
                dispatchPrevPara = {},
                dispatchNextPara = {},
                dispatchPrevChap = {},
                dispatchNextChap = {},
                dispatchStop = {},
                dispatchCycleSpeed = {
                    rateIndex = (rateIndex + 1) % rates.size
                    observed.add(rates[rateIndex])
                }
            )
            assertTrue(handled)
        }

        assertEquals(listOf(1.25f, 1.5f, 1.75f, 2.0f, 1.0f), observed)

        val unknownHandled = MediaSessionPlayerDelegate.handleCustomAction(
            action = "com.novelarrow.reader.UNKNOWN",
            dispatchPlay = {},
            dispatchPause = {},
            dispatchPrevPara = {},
            dispatchNextPara = {},
            dispatchPrevChap = {},
            dispatchNextChap = {},
            dispatchStop = {}
        )
        assertFalse(unknownHandled)
    }

    @Test
    fun mediaIdDispatch_handlesNovelContinueChapterAndAudioFile() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val provider = AutoMediaLibraryProvider(context)
        val dispatchedChapters = mutableListOf<Pair<String, String?>>()
        val dispatchedAudioFiles = mutableListOf<File>()

        val callback = AutoMediaLibraryCallback(
            context = context,
            provider = provider,
            scope = TestScope(StandardTestDispatcher()),
            playChapterById = { novelId, chapterId ->
                dispatchedChapters.add(novelId to chapterId)
            },
            playAudioFile = { file ->
                dispatchedAudioFiles.add(file)
            }
        )

        val chapterMediaId = AutoMediaIds.chapterId("novel-1", "chap-42")
        assertTrue(callback.dispatchMediaItemId(chapterMediaId))
        assertEquals(listOf("novel-1" to "chap-42"), dispatchedChapters)

        val continueMediaId = AutoMediaIds.novelContinueId("novel-2")
        assertTrue(callback.dispatchMediaItemId(continueMediaId))
        assertEquals(listOf("novel-1" to "chap-42", "novel-2" to null), dispatchedChapters)

        val audioPath = "/storage/emulated/0/NovelReader/audio/chapter1.mp3"
        val audioMediaId = AutoMediaIds.audioFileId(audioPath)
        assertTrue(callback.dispatchMediaItemId(audioMediaId))
        assertEquals(listOf(File(audioPath)), dispatchedAudioFiles)

        assertFalse(callback.dispatchMediaItemId(AutoMediaIds.TAB_NOVELS))
        assertFalse(callback.dispatchMediaItemId(AutoMediaIds.novelId("novel-1")))
        assertFalse(callback.dispatchMediaItemId("invalid_id"))
        assertEquals(2, dispatchedChapters.size)
        assertEquals(1, dispatchedAudioFiles.size)
    }

    @Test
    fun urilessAndBlankMediaItems_triggerRestoreLastSession() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val provider = AutoMediaLibraryProvider(context)
        var restoreCount = 0

        val callback = AutoMediaLibraryCallback(
            context = context,
            provider = provider,
            scope = this,
            restoreLastSession = { restoreCount++ }
        )

        val blankItem = MediaItem.Builder()
            .setMediaId("")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Resume").build())
            .build()

        callback.dispatchOrFallback(listOf(blankItem), listOf(blankItem), preferredIndex = 0)
        assertEquals(1, restoreCount)

        callback.dispatchOrFallback(listOf(blankItem), listOf(blankItem), preferredIndex = null)
        assertEquals(2, restoreCount)
    }

    @Test
    fun searchQueryItem_usesSearchBranchInsteadOfRestoreFallback() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val provider = AutoMediaLibraryProvider(context)
        var restoreCount = 0

        val callback = AutoMediaLibraryCallback(
            context = context,
            provider = provider,
            scope = this,
            restoreLastSession = { restoreCount++ }
        )

        val queryItem = MediaItem.Builder()
            .setMediaId("")
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setSearchQuery("Nonexistent Novel Query")
                    .build()
            )
            .build()

        callback.dispatchOrFallback(listOf(queryItem), listOf(queryItem), preferredIndex = 0)
        assertEquals(0, restoreCount)
    }

    @Test
    fun paragraphWindowTimeline_handlesStartMiddleEndAndSingleBounds() {
        val meta = MediaMetadata.Builder().setTitle("Current").build()

        val start = AutoParagraphWindowTimeline.build(
            chapterTitle = "Ch 1",
            novelTitle = "Novel",
            currentParagraphIndex = 0,
            totalParagraphs = 3,
            previousText = "",
            currentText = "First",
            nextText = "Second",
            speechRate = 1.0f,
            currentMediaMetadata = meta,
            durationMs = 10_000L
        )
        assertNotNull(start)
        assertEquals(2, start!!.windowCount)
        assertEquals(0, start.activeWindowIndex)
        assertEquals(0, start.paragraphIndexForWindow(0))
        assertEquals(1, start.paragraphIndexForWindow(1))

        val middle = AutoParagraphWindowTimeline.build(
            chapterTitle = "Ch 1",
            novelTitle = "Novel",
            currentParagraphIndex = 1,
            totalParagraphs = 3,
            previousText = "First",
            currentText = "Second",
            nextText = "Third",
            speechRate = 1.25f,
            currentMediaMetadata = meta,
            durationMs = 10_000L
        )
        assertNotNull(middle)
        assertEquals(3, middle!!.windowCount)
        assertEquals(1, middle.activeWindowIndex)
        assertEquals(0, middle.paragraphIndexForWindow(0))
        assertEquals(1, middle.paragraphIndexForWindow(1))
        assertEquals(2, middle.paragraphIndexForWindow(2))

        val end = AutoParagraphWindowTimeline.build(
            chapterTitle = "Ch 1",
            novelTitle = "Novel",
            currentParagraphIndex = 2,
            totalParagraphs = 3,
            previousText = "Second",
            currentText = "Third",
            nextText = "",
            speechRate = 1.5f,
            currentMediaMetadata = meta,
            durationMs = 10_000L
        )
        assertNotNull(end)
        assertEquals(2, end!!.windowCount)
        assertEquals(1, end.activeWindowIndex)
        assertEquals(1, end.paragraphIndexForWindow(0))
        assertEquals(2, end.paragraphIndexForWindow(1))

        val single = AutoParagraphWindowTimeline.build(
            chapterTitle = "Ch 1",
            novelTitle = "Novel",
            currentParagraphIndex = 0,
            totalParagraphs = 1,
            previousText = "",
            currentText = "Only",
            nextText = "",
            speechRate = 2.0f,
            currentMediaMetadata = meta,
            durationMs = 0L
        )
        assertNotNull(single)
        assertEquals(1, single!!.windowCount)
        assertEquals(0, single.activeWindowIndex)

        assertNull(
            AutoParagraphWindowTimeline.build(
                chapterTitle = "Ch 1",
                novelTitle = "Novel",
                currentParagraphIndex = 0,
                totalParagraphs = 0,
                previousText = "",
                currentText = "",
                nextText = "",
                speechRate = 1.0f,
                currentMediaMetadata = meta,
                durationMs = 0L
            )
        )

        assertEquals("1.0x", AutoParagraphWindowTimeline.formatSpeedLabel(1.0f))
        assertEquals("1.25x", AutoParagraphWindowTimeline.formatSpeedLabel(1.25f))
        assertEquals("1.5x", AutoParagraphWindowTimeline.formatSpeedLabel(1.5f))
        assertEquals("1.75x", AutoParagraphWindowTimeline.formatSpeedLabel(1.75f))
        assertEquals("2.0x", AutoParagraphWindowTimeline.formatSpeedLabel(2.0f))
    }

    @Test
    fun autoForwardingPlayer_blocksPlaylistMutationsAndDispatchesSpeedAndTimelineSeek() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val forwardedMutations = mutableListOf<String>()
        val mutationNames = setOf(
            "setMediaItem", "setMediaItems",
            "addMediaItem", "addMediaItems",
            "replaceMediaItem", "replaceMediaItems",
            "removeMediaItem", "removeMediaItems",
            "clearMediaItems", "moveMediaItem", "moveMediaItems"
        )
        val basePlayer = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            if (method.name in mutationNames) {
                forwardedMutations.add(method.name)
                null
            } else {
                when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> C.TIME_UNSET
                    Float::class.javaPrimitiveType -> 1.0f
                    Player.Commands::class.java -> Player.Commands.EMPTY
                    else -> null
                }
            }
        } as Player

        var lastSpeed: Float? = null
        var lastSeekPara: Int? = null
        var lastVirtualSeek: Long? = null
        val player = AutoForwardingPlayer(
            context = context,
            basePlayer = basePlayer,
            currentMetadataProvider = { MediaMetadata.Builder().setTitle("T").build() },
            virtualDurationMsProvider = { 10_000L },
            virtualPositionMsProvider = { 1_000L },
            onSeekToVirtual = { lastVirtualSeek = it },
            dispatchPlay = {},
            dispatchPause = {},
            dispatchStop = {},
            dispatchNextChap = {},
            dispatchPrevChap = {},
            dispatchSeekToPara = { lastSeekPara = it },
            dispatchSetSpeed = { lastSpeed = it },
            speechRateProvider = { 1.5f },
            sourceProvider = { PlaybackSource.READER },
            isPlayingProvider = { true }
        )

        val uriLess = MediaItem.Builder().setMediaId("chap_1").build()
        player.setMediaItems(mutableListOf(uriLess))
        player.addMediaItems(mutableListOf(uriLess))
        player.clearMediaItems()
        assertTrue(forwardedMutations.isEmpty())

        player.setPlaybackSpeed(1.75f)
        assertEquals(1.75f, lastSpeed)
        assertEquals(1.5f, player.playbackParameters.speed, 0.001f)

        val timeline = AutoParagraphWindowTimeline.build(
            chapterTitle = "Ch 1",
            novelTitle = "Novel",
            currentParagraphIndex = 5,
            totalParagraphs = 10,
            previousText = "Prev",
            currentText = "Curr",
            nextText = "Next",
            speechRate = 1.5f,
            currentMediaMetadata = MediaMetadata.Builder().setTitle("Curr").build(),
            durationMs = 10_000L
        )
        player.updateParagraphTimeline(timeline)
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(2, player.nextMediaItemIndex)
        assertEquals(0, player.previousMediaItemIndex)
        player.seekTo(0, 0L)
        assertEquals(4, lastSeekPara)
        player.seekTo(2, 0L)
        assertEquals(6, lastSeekPara)
        player.seekTo(1, 2_500L)
        assertEquals(2_500L, lastVirtualSeek)

        val layout = MediaSessionPlayerDelegate.buildAutoCustomLayout(1.75f)
        assertEquals("1.75x", layout[0].displayName.toString())
        assertEquals(com.novelarrow.reader.R.drawable.ic_auto_speed_175x, layout[0].iconResId)
        assertEquals(Bundle.EMPTY.size(), 0)
    }
}
