package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Fb2ReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val xml = """<?xml version="1.0" encoding="UTF-8"?><FictionBook>
        <description><title-info><author><first-name>نجيب</first-name><last-name>محفوظ</last-name></author>
        <book-title>الطريق</book-title><lang>ar</lang></title-info></description>
        <body><section><title><p>الأول</p></title><p>$ARABIC</p></section>
        <section><title><p>الثاني</p></title><p>نص آخر.</p></section></body>
        <body name="notes"><section><p>حاشية</p></section></body></FictionBook>"""

    @Test fun sectionsBecomeChaptersWithoutNotes() {
        val book = Fb2Reader.read(file(temp.root, "a.fb2", xml.toByteArray()))
        assertEquals("الطريق", book.title)
        assertEquals("نجيب محفوظ", book.author)
        assertEquals(listOf("الأول", "الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(ARABIC), book.chapters[0].paragraphs)
    }

    @Test fun zippedFileIsRead() {
        assertEquals(2, Fb2Reader.read(zip(temp.root, "a.fb2.zip", "a.fb2" to xml)).chapters.size)
    }

    @Test fun truncatedFilesAreRejected() {
        assertBroken { Fb2Reader.read(truncated(file(temp.root, "a.fb2", xml.toByteArray()))) }
        assertBroken { Fb2Reader.read(truncated(zip(temp.root, "b.fb2.zip", "a.fb2" to xml))) }
    }
}
