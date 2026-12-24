package com.novelarrow.reader.data.importer

import java.io.ByteArrayOutputStream

internal fun ByteArray.u8(at: Int): Int = this[at].toInt() and 0xFF
internal fun ByteArray.u16(at: Int): Int = (u8(at) shl 8) or u8(at + 1)
internal fun ByteArray.u32(at: Int): Long = (u16(at).toLong() shl 16) or u16(at + 2).toLong()

/** Sizes in MOBI files are 32-bit; anything beyond an Int is damage. */
internal fun ByteArray.int(at: Int): Int = u32(at).let {
    if (it > Int.MAX_VALUE) throw BookException(BookException.Reason.DAMAGED)
    it.toInt()
}

/** Turns one compressed text record into plain bytes. */
internal fun interface MobiDecompress {

    fun unpack(record: ByteArray): ByteArray

    companion object {
        /** Real text records hold 4 KB. */
        const val MAX_RECORD_BYTES = 1024 * 1024

        val none = MobiDecompress { it }

        val palmDoc = MobiDecompress { record ->
            val out = ByteArray(record.size * 5 + 16)
            var size = 0
            var at = 0
            while (at < record.size) {
                val code = record.u8(at++)
                when (code) {
                    in 1..8 -> repeat(code) { if (at < record.size) out[size++] = record[at++] }
                    in 0..0x7F -> out[size++] = code.toByte()
                    in 0xC0..0xFF -> {
                        out[size++] = ' '.code.toByte()
                        out[size++] = (code xor 0x80).toByte()
                    }
                    else -> if (at < record.size) {
                        val pair = (code shl 8) or record.u8(at++)
                        val distance = (pair and 0x3FFF) shr 3
                        if (distance == 0 || distance > size) throw BookException(BookException.Reason.DAMAGED)
                        repeat((pair and 7) + 3) {
                            out[size] = out[size - distance]
                            size++
                        }
                    }
                }
            }
            out.copyOf(size)
        }
    }
}

/** Huffman codes for phrases; a phrase can itself be compressed. */
internal class HuffCdic(huff: ByteArray, cdics: List<ByteArray>) : MobiDecompress {

    private class Phrase(var bytes: ByteArray, var plain: Boolean, var open: Boolean = false)

    private val byPrefix: LongArray
    private val minCode = LongArray(33)
    private val maxCode = LongArray(33)
    private val phrases = mutableListOf<Phrase>()

    init {
        require(huff, "HUFF")
        val prefixes = huff.int(8)
        val lengths = huff.int(12)
        byPrefix = LongArray(256) { huff.u32(prefixes + it * 4) }
        for (length in 1..32) {
            minCode[length] = huff.u32(lengths + (length - 1) * 8) shl (32 - length)
            maxCode[length] = ((huff.u32(lengths + (length - 1) * 8 + 4) + 1) shl (32 - length)) - 1
        }
        for (cdic in cdics) {
            require(cdic, "CDIC")
            val count = minOf(1L shl cdic.int(12).coerceIn(0, 31), cdic.u32(8) - phrases.size).toInt()
            for (i in 0 until count) {
                val at = 16 + cdic.u16(16 + i * 2)
                val length = cdic.u16(at)
                phrases += Phrase(cdic.copyOfRange(at + 2, at + 2 + (length and 0x7FFF)), length and 0x8000 != 0)
            }
        }
    }

    private fun require(record: ByteArray, magic: String) {
        if (String(record, 0, 4, Charsets.ISO_8859_1) != magic) throw BookException(BookException.Reason.DAMAGED)
    }

    override fun unpack(record: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val bits = record.size * 8L
        var at = 0L
        while (true) {
            val code = window(record, at)
            val entry = byPrefix[(code ushr 24).toInt()]
            var length = (entry and 0x1F).toInt()
            if (length == 0) throw BookException(BookException.Reason.DAMAGED)
            var max = (((entry ushr 8) + 1) shl (32 - length)) - 1
            if (entry and 0x80 == 0L) {
                while (code < minCode[length]) {
                    if (++length > 32) throw BookException(BookException.Reason.DAMAGED)
                }
                max = maxCode[length]
            }
            at += length
            if (at > bits) return out.toByteArray()
            out.write(phrase(((max - code) ushr (32 - length)).toInt()))
            if (out.size() > MobiDecompress.MAX_RECORD_BYTES) throw BookException(BookException.Reason.DAMAGED)
        }
    }

    private fun phrase(index: Int): ByteArray {
        val phrase = phrases[index]
        if (!phrase.plain) {
            // A phrase that contains itself would never end.
            if (phrase.open) throw BookException(BookException.Reason.DAMAGED)
            phrase.open = true
            phrase.bytes = unpack(phrase.bytes)
            phrase.plain = true
        }
        return phrase.bytes
    }

    /** The 32 bits from bit [at], with zeros after the end. */
    private fun window(record: ByteArray, at: Long): Long {
        val first = (at / 8).toInt()
        var value = 0L
        for (i in 0..4) value = (value shl 8) or (if (first + i < record.size) record.u8(first + i).toLong() else 0L)
        return (value ushr (8 - (at % 8).toInt())) and 0xFFFFFFFFL
    }
}
