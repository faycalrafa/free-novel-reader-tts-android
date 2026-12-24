package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HtmlBookReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val html = """<html lang="ar"><head><title>رواية</title><style>p{}</style></head><body>
        <h1>العنوان</h1><h2>الأول</h2><p>$ARABIC</p><h2>الثاني</h2><div>سطر<br>سطر آخر</div></body></html>"""

    @Test fun secondLevelSplitsWhenFirstIsTheTitle() {
        val book = HtmlBookReader.read(file(temp.root, "a.html", html.toByteArray()))
        assertEquals("رواية", book.title)
        assertEquals("ar", book.language)
        assertEquals(listOf("الأول", "الثاني"), book.chapters.map { it.title })
        assertEquals(listOf("سطر", "سطر آخر"), book.chapters[1].paragraphs)
    }

    @Test fun truncatedFileIsRejected() {
        assertBroken { HtmlBookReader.read(truncated(file(temp.root, "b.html", html.toByteArray()))) }
    }
}
