package com.novelarrow.phonon.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class WavAndNamesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun tone(samples: Int): ByteArray {
        val pcm = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(samples) { pcm.putShort((sin(2 * PI * 440 * it / 24000) * 10000).toInt().toShort()) }
        return pcm.array()
    }

    @Test
    fun headerHoldsTheSizes() {
        val file = folder.newFile("a.wav")
        WavWriter(file).use {
            it.write(tone(100))
            it.write(tone(50))
        }
        val bytes = file.readBytes()
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(344, bytes.size)
        assertEquals("RIFF", String(bytes, 0, 4))
        assertEquals(336, header.getInt(4))
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(24000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(300, header.getInt(40))
    }

    @Test
    fun encodesAToneToMp3() {
        val wav = folder.newFile("tone.wav")
        WavWriter(wav).use { it.write(tone(48000)) }
        val mp3 = folder.root.resolve("نغمة.mp3")
        encodeMp3(wav, mp3)
        // Two seconds at 128 kbit/s are about 32 kB.
        assertTrue(mp3.length().toString(), mp3.length() in 28_000..40_000)
    }

    @Test
    fun namesComeFromTheFirstWords() {
        assertEquals("مرحبا بكم في الاستوديو", audioName("  مرحبا بكم\nفي الاستوديو  "))
        assertEquals("What a day", audioName("..What? a/ \"day\"\u0000"))
        assertEquals("one two three four five six seven eight", audioName("one two three four five six seven eight nine ten"))
        assertEquals("x".repeat(40), audioName("x".repeat(60)))
        assertEquals("Phonon", audioName(" ?* ... "))
    }

    @Test
    fun takenNamesGetANumber() {
        val taken = setOf("a.mp3", "a (2).mp3")
        assertEquals("b.mp3", freeName("b.mp3") { it in taken })
        assertEquals("a (3).mp3", freeName("a.mp3") { it in taken })
    }
}
