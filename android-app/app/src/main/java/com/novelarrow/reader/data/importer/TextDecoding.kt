package com.novelarrow.reader.data.importer

import com.novelarrow.reader.util.AppLogger
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Turns the bytes of a text file into a string when the file may not say its encoding. */
object TextDecoding {

    private const val SAMPLE = 64 * 1024
    private val declared = Regex("""(?:charset|encoding)\s*=\s*["']?([A-Za-z0-9._:\-]+)""", RegexOption.IGNORE_CASE)

    fun decode(bytes: ByteArray): String {
        fun startsWith(vararg mark: Int) =
            bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        if (startsWith(0xEF, 0xBB, 0xBF)) return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        if (startsWith(0xFF, 0xFE)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (startsWith(0xFE, 0xFF)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        utf16WithoutMark(bytes)?.let { return String(bytes, it) }
        strictUtf8(bytes)?.let { return it }
        damagedUtf8(bytes)?.let { return it }
        declaredCharset(bytes)?.let { return String(bytes, it) }
        val arabic = Charset.forName("windows-1256")
        if (looksArabic(String(bytes, 0, minOf(bytes.size, SAMPLE), arabic))) return String(bytes, arabic)
        return String(bytes, Charset.forName("windows-1252"))
    }

    /** Spaces and line ends leave a zero byte on one side only of each UTF-16 pair. */
    private fun utf16WithoutMark(bytes: ByteArray): Charset? {
        val length = minOf(bytes.size, SAMPLE) / 2 * 2
        var even = 0
        var odd = 0
        for (i in 0 until length) {
            if (bytes[i].toInt() == 0) {
                if (i % 2 == 0) even++ else odd++
            }
        }
        val enough = maxOf(1, length / 50)
        return when {
            odd >= enough && even <= odd / 10 -> Charsets.UTF_16LE
            even >= enough && odd <= even / 10 -> Charsets.UTF_16BE
            else -> null
        }
    }

    /** A character cut off at the very end of the file is left out. */
    private fun strictUtf8(bytes: ByteArray): String? {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val input = ByteBuffer.wrap(bytes)
        val output = CharBuffer.allocate(bytes.size + 1)
        if (decoder.decode(input, output, false).isError) return null
        output.flip()
        return output.toString()
    }

    /** UTF-8 with a few bad bytes; UTF-8 Arabic read as windows-1256 would look like Arabic too. */
    private fun damagedUtf8(bytes: ByteArray): String? {
        val text = String(bytes, Charsets.UTF_8)
        var valid = 0
        var bad = 0
        for (c in text) {
            if (c == '\uFFFD') bad++ else if (c.code > 127 && !c.isLowSurrogate()) valid++
        }
        return text.takeIf { valid > 0 && bad * 50 <= valid }
    }

    private fun declaredCharset(bytes: ByteArray): Charset? {
        val head = String(bytes, 0, minOf(bytes.size, 2048), Charsets.ISO_8859_1)
        if (!head.trimStart().startsWith("<")) return null
        val name = declared.find(head)?.groupValues?.get(1) ?: return null
        if (name.equals("utf-8", ignoreCase = true)) return null
        return try {
            Charset.forName(name)
        } catch (e: IllegalArgumentException) {
            AppLogger.w("TextDecoding", "Unknown declared charset $name", e)
            null
        }
    }

    private fun looksArabic(text: String): Boolean {
        var letters = 0
        var arabic = 0
        var words = 0
        var mixed = 0
        for (word in text.split(Regex("\\s+"))) {
            var here = 0
            var latin = 0
            for (c in word) {
                if (!c.isLetter()) continue
                letters++
                if (c in '\u0600'..'\u06FF') here++ else latin++
            }
            arabic += here
            if (here > 0) words++
            if (here > 0 && latin > 0) mixed++
        }
        return arabic > 0 && arabic * 2 > letters && mixed * 5 <= words
    }
}
