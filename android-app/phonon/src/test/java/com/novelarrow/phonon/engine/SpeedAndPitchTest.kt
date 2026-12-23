package com.novelarrow.phonon.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpeedAndPitchTest {
    private val tone = FloatArray(24000) { (0.5 * sin(2 * PI * 220 * it / 24000)).toFloat() }

    private fun convert(rate: Float, pitch: Float): ByteArray {
        val converter = SpeedAndPitch(rate, pitch)
        val pieces = tone.toList().chunked(1920).map { converter.process(it.toFloatArray()) }
        return (pieces + converter.finish()).fold(ByteArray(0)) { all, piece -> all + piece }
    }

    private fun seconds(pcm: ByteArray) = pcm.size / 48000.0

    @Test
    fun normalSpeedKeepsEverySample() {
        assertEquals(48000, convert(1f, 1f).size)
    }

    @Test
    fun doubleSpeedHalvesTheLength() {
        val length = seconds(convert(2f, 1f))
        assertTrue("$length", length in 0.45..0.55)
    }

    @Test
    fun pitchKeepsTheLength() {
        val length = seconds(convert(1f, 1.5f))
        assertTrue("$length", length in 0.95..1.05)
    }

    @Test
    fun notANumberIsSilence() {
        assertArrayEquals(ByteArray(4), SpeedAndPitch(1f, 1f).process(floatArrayOf(Float.NaN, Float.NaN)))
    }
}
