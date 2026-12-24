package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class TextDecodingTest {
    private val text = "$ARABIC\n$ARABIC\n"

    @Test fun recognizesUnicodeForms() {
        assertEquals(text, TextDecoding.decode(text.toByteArray()))
        assertEquals(text, TextDecoding.decode(("\uFEFF$text").toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, TextDecoding.decode(text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, TextDecoding.decode(text.toByteArray(Charsets.UTF_16BE)))
    }

    @Test fun cutOffUtf8CharacterIsDropped() {
        val bytes = "نص".toByteArray()
        assertEquals("ن", TextDecoding.decode(bytes.copyOf(bytes.size - 1)))
    }

    @Test fun damagedUtf8StaysUtf8() {
        val bytes = text.repeat(5).toByteArray()
        bytes[0] = 'x'.code.toByte()
        val decoded = TextDecoding.decode(bytes)
        assertEquals("x\uFFFD" + text.repeat(5).drop(1), decoded)
    }

    @Test fun legacyEncodings() {
        assertEquals(text, TextDecoding.decode(text.toByteArray(charset("windows-1256"))))
        val french = "Voilà, la fenêtre était fermée à clé."
        assertEquals(french, TextDecoding.decode(french.toByteArray(charset("windows-1252"))))
        val markup = """<?xml version="1.0" encoding="windows-1251"?><a>Привет</a>"""
        assertEquals(markup, TextDecoding.decode(markup.toByteArray(charset("windows-1251"))))
    }
}
