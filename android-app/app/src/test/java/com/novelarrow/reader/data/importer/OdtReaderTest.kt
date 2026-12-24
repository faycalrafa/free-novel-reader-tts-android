package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OdtReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private fun odt(name: String) = zip(
        temp.root, name,
        "content.xml" to """<office:document-content><office:body><office:text>
            <text:h text:outline-level="1">الأول</text:h><text:p>$ARABIC</text:p>
            <text:h text:outline-level="1">الثاني</text:h><text:p>نص<text:s/><text:span>آخر.</text:span></text:p>
            </office:text></office:body></office:document-content>""",
        "meta.xml" to "<office:document-meta><dc:title>رواية</dc:title></office:document-meta>",
    )

    @Test fun topHeadingsSplit() {
        val book = OdtReader.read(odt("a.odt"))
        assertEquals("رواية", book.title)
        assertEquals(listOf("الأول", "الثاني"), book.chapters.map { it.title })
        assertEquals(listOf("نص آخر."), book.chapters[1].paragraphs)
    }

    @Test fun truncatedFileIsRejected() {
        assertBroken { OdtReader.read(truncated(odt("b.odt"))) }
    }
}
