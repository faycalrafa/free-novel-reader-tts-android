package com.novelarrow.phonon.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPiecesTest {
    private fun solid(text: String) = text.filterNot { it.isWhitespace() }

    private fun check(text: String, max: Int): List<String> {
        val pieces = splitForSpeech(text, max)
        assertEquals(solid(text), solid(pieces.joinToString("")))
        assertTrue(pieces.toString(), pieces.all { it.isNotBlank() && it.length <= max })
        return pieces
    }

    @Test
    fun cutsAfterArabicSentencesThenCommas() {
        assertEquals(listOf("كيف حالك؟", "أنا بخير.", "شكرا لك"), check("كيف حالك؟ أنا بخير. شكرا لك", 12))
        assertEquals(listOf("واحد، اثنان،", "ثلاثة وأربعة"), check("واحد، اثنان، ثلاثة وأربعة", 14))
    }

    @Test
    fun keepsANumberWholeAndCutsAtLineBreaks() {
        assertEquals(listOf("A.", "Pi: 3.14159"), check("A. Pi: 3.14159", 12))
        assertEquals(listOf("A title", "and text"), check("A title\nand text", 12))
    }

    @Test
    fun separatesParagraphs() {
        assertEquals(listOf("one", "two"), splitForSpeech("one\n\n  \ntwo"))
        assertEquals(emptyList<String>(), splitForSpeech(" \n\n "))
    }

    @Test
    fun cutsLongWordsWithoutBreakingSurrogates() {
        val pieces = check("a" + "😀".repeat(20), 8)
        assertTrue(pieces.none { it.last().isHighSurrogate() || it.first().isLowSurrogate() })
        check("x".repeat(1000), 400)
    }
}
