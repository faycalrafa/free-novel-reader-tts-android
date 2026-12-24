package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.coroutines.cancellation.CancellationException

class TextBookReaderTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun windows1256TextSplitsAtArabicHeadings() {
        val text = "الفصل الأول\r\n$ARABIC\r\n\r\nالفصل الثاني\r\nنص آخر.\r\n"
        val book = TextBookReader.read(file(temp.root, "a.txt", text.toByteArray(charset("windows-1256"))))
        assertEquals(listOf("الفصل الأول", "الفصل الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(ARABIC), book.chapters[0].paragraphs)
    }

    @Test fun markdownHeadingsSplitAndMarkupIsRemoved() {
        val text = "# الرواية\n\n## الأول\n\n**$ARABIC**\n\n## الثاني\n\n[رابط](http://x.test) هنا\n"
        val book = TextBookReader.read(file(temp.root, "a.md", text.toByteArray()))
        assertEquals("الرواية", book.title)
        assertEquals(listOf("الأول", "الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(ARABIC), book.chapters[0].paragraphs)
        assertEquals(listOf("رابط هنا"), book.chapters[1].paragraphs)
    }

    @Test fun cutOffOrBinaryFilesAreRejected() {
        assertBroken { TextBookReader.read(file(temp.root, "b.txt", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))) }
        assertBroken { TextBookReader.read(file(temp.root, "c.txt", ByteArray(200) { (it % 8 + 1).toByte() })) }
    }

    @Test(expected = CancellationException::class)
    fun cancellationPassesThrough() {
        TextBookReader.read(file(temp.root, "d.txt", ARABIC.toByteArray()), ensureActive = { throw CancellationException() })
    }
}
