package com.novelarrow.reader.data.parser

import com.novelarrow.reader.util.mostlyArabic
import java.util.regex.Pattern

internal object SentenceSplitter {

    private const val CLOSERS = "[\"'”’」』）］｝»)\\]}]*"
    private val END = endPattern(".!?؟۔")

    // The ellipsis ends a sentence in Arabic text only; other text is cut as before.
    private val ARABIC_END = endPattern(".!?؟۔…")

    /** A mark inside a word or a number such as 3.14 does not end a sentence. */
    private fun endPattern(marks: String): Pattern =
        Pattern.compile("[$marks]+$CLOSERS(?=\\s|$)|[。！？]+$CLOSERS")

    /** The characters that end a sentence in [text]. */
    fun sentenceEnds(text: String): String = if (mostlyArabic(text)) ".!?。！？؟۔…" else ".!?。！？؟۔"

    /** Where text without a sentence end may be cut when it is too long. */
    const val CLAUSE_BREAKS = "؛،"

    fun containsPunctuation(text: String): Boolean {
        val ends = sentenceEnds(text)
        return text.any { it in ends }
    }

    fun splitIntoSentences(text: String): List<String> {
        val ends = sentenceEnds(text)
        val sentences = mutableListOf<String>()
        var start = 0
        fun add(until: Int) {
            val s = text.substring(start, until).trim()
            if (s.length >= 2 && s.any { it !in ends }) sentences.add(s)
            start = until
        }
        val matcher = (if (mostlyArabic(text)) ARABIC_END else END).matcher(text)
        while (matcher.find()) add(matcher.end())
        add(text.length)
        return if (sentences.isNotEmpty()) sentences else listOf(text)
    }
}
