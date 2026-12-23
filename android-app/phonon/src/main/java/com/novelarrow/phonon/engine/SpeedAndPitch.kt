package com.novelarrow.phonon.engine

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Turns the model's 24 kHz mono floats into 16-bit PCM at the asked speed and pitch. */
class SpeedAndPitch(rate: Float, pitch: Float) {
    private val sonic: SonicAudioProcessor? = run {
        val speed = if (rate.isNaN()) 1f else rate.coerceIn(0.5f, 3f)
        val tone = if (pitch.isNaN()) 1f else pitch.coerceIn(0.5f, 2f)
        if (speed == 1f && tone == 1f) {
            null
        } else {
            SonicAudioProcessor().apply {
                setSpeed(speed)
                setPitch(tone)
                configure(AudioProcessor.AudioFormat(SAMPLE_RATE, 1, C.ENCODING_PCM_16BIT))
                flush()
            }
        }
    }

    /** The audio ready so far, which may be empty. */
    fun process(samples: FloatArray): ByteArray {
        val pcm = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) {
            val safe = if (sample.isNaN()) 0f else sample.coerceIn(-1f, 1f)
            pcm.putShort((safe * Short.MAX_VALUE).roundToInt().toShort())
        }
        pcm.flip()
        val processor = sonic ?: return ByteArray(pcm.remaining()).also { pcm.get(it) }
        processor.queueInput(pcm)
        return drain(processor)
    }

    /** The audio still held back. Call once, after the last [process]. */
    fun finish(): ByteArray {
        val processor = sonic ?: return ByteArray(0)
        processor.queueEndOfStream()
        return drain(processor)
    }

    private fun drain(processor: SonicAudioProcessor): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val buffer = processor.output
            if (!buffer.hasRemaining()) break
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    companion object {
        const val SAMPLE_RATE = 24000
    }
}
