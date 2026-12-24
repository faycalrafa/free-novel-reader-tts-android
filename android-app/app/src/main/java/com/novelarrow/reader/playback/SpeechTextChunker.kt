package com.novelarrow.reader.playback

import com.novelarrow.reader.data.parser.SentenceSplitter
import com.novelarrow.reader.util.mostlyArabic

/** Cuts text that is longer than an engine takes in one go. */
internal object SpeechTextChunker {

    private val PUNCT_BREAK_REGEX = breakAfter("!?。！？؟۔")
    private val ARABIC_BREAK_REGEX = breakAfter("!?。！？؟۔…")

    // A dot before a digit belongs to a number.
    private fun breakAfter(marks: String) = Regex("""(?:\.(?!\d)|[$marks\n])\s*["'”’」』）］｝»\)\}\]]*\s*""")

    /**
     * Splits long text into chunks that do not exceed the TTS engine max input length.
     */
    fun split(text: String, maxChunkSize: Int): List<String> {
        if (text.length <= maxChunkSize) return listOf(text)
        val chunks = mutableListOf<String>()
        var remaining = text
        while (remaining.isNotEmpty()) {
            if (remaining.length <= maxChunkSize) {
                chunks.add(remaining)
                break
            }
            var breakIdx = -1
            val candidate = remaining.substring(0, maxChunkSize)
            val regex = if (mostlyArabic(candidate)) ARABIC_BREAK_REGEX else PUNCT_BREAK_REGEX
            val punctMatch = regex.findAll(candidate).lastOrNull()
            val clause = candidate.lastIndexOfAny(SentenceSplitter.CLAUSE_BREAKS.toCharArray())
            if (punctMatch != null && punctMatch.range.last > maxChunkSize / 3) {
                breakIdx = punctMatch.range.last + 1
            } else if (clause > maxChunkSize / 3) {
                breakIdx = clause + 1
            } else {
                val lastSpace = candidate.lastIndexOf(' ')
                if (lastSpace > maxChunkSize / 3) {
                    breakIdx = lastSpace + 1
                }
            }
            if (breakIdx <= 0) {
                breakIdx = maxChunkSize
            }
            val chunk = remaining.substring(0, breakIdx).trim()
            if (chunk.isNotEmpty()) chunks.add(chunk)
            remaining = remaining.substring(breakIdx).trim()
        }
        return chunks.ifEmpty { listOf(text) }
    }
}
