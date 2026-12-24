package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BookFormatsTest {
    @get:Rule val temp = TemporaryFolder()

    private fun detectZip(vararg entries: Pair<String, String>) =
        BookFormats.detect("كتاب.bin", null, zip(temp.root, "z", *entries).readBytes())

    @Test fun signatureComesBeforeNameAndType() {
        assertEquals(BookFormat.PDF, BookFormats.detect("a.txt", "text/plain", "%PDF-1.7".toByteArray()))
        assertEquals(BookFormat.RTF, BookFormats.detect(null, null, "{\\rtf1}".toByteArray()))
        val mobi = ByteArray(80).also { "BOOKMOBI".toByteArray().copyInto(it, 60) }
        assertEquals(BookFormat.MOBI, BookFormats.detect(null, null, mobi))
        assertEquals(BookFormat.EPUB, detectZip("mimetype" to "application/epub+zip"))
        assertEquals(BookFormat.DOCX, detectZip("[Content_Types].xml" to "x", "word/document.xml" to "x"))
        assertEquals(BookFormat.ODT, detectZip("content.xml" to "x"))
        assertEquals(BookFormat.FB2, detectZip("رواية.fb2" to "x"))
    }

    @Test fun fallsBackToNameThenType() {
        assertEquals(BookFormat.MARKDOWN, BookFormats.detect("رواية.MD", "text/plain", ARABIC.toByteArray()))
        assertEquals(BookFormat.HTML, BookFormats.detect("رواية", "text/html; charset=utf-8", ByteArray(0)))
        assertNull(BookFormats.detect("a.jpg", "image/jpeg", ByteArray(4)))
        assertEquals(BookFormat.ARCHIVE, detectZip("photo.jpg" to "x"))
    }
}
