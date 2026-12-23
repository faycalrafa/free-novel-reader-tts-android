package com.novelarrow.phonon

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class EngineSpeaksTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var tts: TextToSpeech

    @Before
    fun connect() {
        val connected = CountDownLatch(1)
        var status = TextToSpeech.ERROR
        tts = TextToSpeech(context, { status = it; connected.countDown() }, "com.novelarrow.phonon")
        assertTrue("engine did not connect", connected.await(90, TimeUnit.SECONDS))
        assertEquals(TextToSpeech.SUCCESS, status)
    }

    @After
    fun disconnect() {
        tts.shutdown()
    }

    @Test
    fun listsEveryVoice() {
        assertTrue(tts.voices.size >= 107)
    }

    @Test
    fun speaksEnglishAndFrench() {
        assertAudible(synthesize("Freya", "The rain had stopped by the time we reached the village.", 1f))
        assertAudible(synthesize("Lucien", "La pluie avait cessé quand nous sommes arrivés au village.", 1f))
    }

    @Test
    fun fasterRateMakesShorterAudio() {
        val text = "The rain had stopped by the time we reached the village, and nobody was in the street."
        val normal = synthesize("Freya", text, 1f).size
        val fast = synthesize("Freya", text, 2f).size
        assertTrue("$fast of $normal", fast < normal * 0.7)
    }

    /** The samples of a 24 kHz mono WAV. */
    private fun synthesize(voice: String, text: String, rate: Float): ShortArray {
        tts.voice = tts.voices.first { it.name == voice }
        tts.setSpeechRate(rate)
        val done = CountDownLatch(1)
        var failed = false
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = done.countDown()

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                failed = true
                done.countDown()
            }
        })
        val file = File(context.cacheDir, "speech.wav")
        file.delete()
        assertEquals(TextToSpeech.SUCCESS, tts.synthesizeToFile(text, null, file, "speech"))
        // The first request waits for the model to be copied and loaded.
        assertTrue("synthesis timed out", done.await(90, TimeUnit.SECONDS))
        assertTrue("synthesis failed", !failed)
        val bytes = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(24000, bytes.getInt(24))
        bytes.position(44)
        return ShortArray(bytes.remaining() / 2) { bytes.short }
    }

    private fun assertAudible(samples: ShortArray) {
        assertTrue("shorter than a second", samples.size > 24000)
        assertTrue("silent", samples.any { abs(it.toInt()) > 1000 })
    }
}
