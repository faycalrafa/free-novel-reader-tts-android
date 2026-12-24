package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RtfReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private fun unicode(text: String) = text.map { "\\u${it.code}?" }.joinToString("")

    private fun hex(text: String) = text.toByteArray(charset("windows-1256"))
        .joinToString("") { "\\'%02x".format(it.toInt() and 0xFF) }

    private val rtf = "{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0 Arial;}{\\f1\\fcharset178 Arabic;}}" +
        "{\\info{\\title ${unicode("رواية")}}}{\\pict 0102}" +
        "\\pard\\outlinelevel0 ${unicode("الأول")}\\par\\pard\\f1 ${hex(ARABIC)}\\par" +
        "\\pard\\outlinelevel0 ${unicode("الثاني")}\\par\\pard\\intbl table\\cell\\row\\pard Caf\\'e9 \\f0 Caf\\'e9\\par}"

    @Test fun readsUnicodeAndCodePages() {
        val book = RtfReader.read(file(temp.root, "a.rtf", rtf.toByteArray()))
        assertEquals("رواية", book.title)
        assertEquals(listOf("الأول", "الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(ARABIC), book.chapters[0].paragraphs)
        assertEquals("Café", book.chapters[1].paragraphs.single().substringAfter(' '))
    }

    @Test fun truncatedFileIsRejected() {
        assertBroken { RtfReader.read(truncated(file(temp.root, "b.rtf", rtf.toByteArray()))) }
    }
}
