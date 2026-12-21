package com.novelarrow.reader.playback

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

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
        assertEquals(NovelAudioPlaybackService.ACTION_PREV_PARA, layout[0].sessionCommand?.customAction)
        assertEquals(NovelAudioPlaybackService.ACTION_NEXT_PARA, layout[1].sessionCommand?.customAction)
        assertEquals(MediaSessionPlayerDelegate.ACTION_CYCLE_SPEED, layout[2].sessionCommand?.customAction)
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
}
