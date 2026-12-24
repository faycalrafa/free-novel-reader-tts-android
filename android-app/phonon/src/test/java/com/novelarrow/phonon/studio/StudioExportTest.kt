package com.novelarrow.phonon.studio

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StudioExportTest {
    @get:Rule val folder = TemporaryFolder()

    private val request = ExportRequest("Hello.\n\nSecond paragraph.", "voice", 1f, AudioFormat.WAV)

    @Test
    fun writesEveryPieceWithSilenceBetweenParagraphs() = runBlocking {
        val spoken = mutableListOf<String>()
        val out = folder.root.resolve("studio")
        StudioExport.start(out, request) { text, _, onAudio ->
            spoken += text
            onAudio(FloatArray(24000))
        }.join()
        val done = StudioExport.state.value as ExportState.Done
        assertEquals(listOf("Hello.", "Second paragraph."), spoken)
        // Two seconds of speech and 200 ms between them.
        assertEquals(44L + 2 * 48000 + 9600, done.file.length())
        assertEquals("Hello. Second paragraph.", done.name)
        assertEquals(2, done.seconds)
        assertTrue(StudioExport.isCurrent(request))
    }

    @Test
    fun cancelStopsAndDeletesTheParts() = runBlocking {
        var pieces = 0
        val out = folder.root.resolve("studio")
        StudioExport.start(out, request) { _, isStopped, onAudio ->
            pieces++
            StudioExport.cancel()
            assertTrue(isStopped())
            onAudio(FloatArray(100))
        }.join()
        assertEquals(1, pieces)
        assertEquals(ExportState.Idle, StudioExport.state.value)
        assertTrue(out.listFiles().isNullOrEmpty())
    }

    @Test
    fun aSpeakerThatFailsLeavesNoFile() = runBlocking {
        val out = folder.root.resolve("studio")
        StudioExport.start(out, request) { _, _, _ -> error("no engine") }.join()
        assertTrue(StudioExport.state.value is ExportState.Failed)
        assertTrue(out.listFiles().isNullOrEmpty())
    }
}
