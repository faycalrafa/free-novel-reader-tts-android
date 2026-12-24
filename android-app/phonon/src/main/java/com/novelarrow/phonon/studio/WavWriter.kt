package com.novelarrow.phonon.studio

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Streams 16-bit mono PCM at 24 kHz into a WAV file. [close] writes the sizes into the header. */
class WavWriter(file: File) : Closeable {
    private val out = RandomAccessFile(file, "rw")

    /** The bytes of audio written so far. */
    var dataBytes = 0L
        private set

    private var closed = false

    init {
        out.setLength(0)
        out.write(header(0))
    }

    fun write(pcm: ByteArray) {
        out.write(pcm)
        dataBytes += pcm.size
    }

    override fun close() {
        if (closed) return
        closed = true
        out.use {
            it.seek(0)
            it.write(header(dataBytes))
        }
    }

    private fun header(data: Long): ByteArray = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt((data + HEADER_BYTES - 8).toInt())
        .put("WAVEfmt ".toByteArray()).putInt(16)
        .putShort(1).putShort(1) // PCM, mono
        .putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2)
        .putShort(2).putShort(16) // bytes per sample, bits per sample
        .put("data".toByteArray()).putInt(data.toInt())
        .array()

    companion object {
        const val SAMPLE_RATE = 24000
        const val HEADER_BYTES = 44
    }
}
