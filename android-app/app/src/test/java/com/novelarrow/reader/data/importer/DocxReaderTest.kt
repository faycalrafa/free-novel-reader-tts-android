package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocxReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private fun paragraph(text: String, style: String? = null) =
        "<w:p>" + style?.let { """<w:pPr><w:pStyle w:val="$it"/></w:pPr>""" }.orEmpty() +
            "<w:r><w:t>$text</w:t></w:r></w:p>"

    private fun docx(name: String) = zip(
        temp.root, name,
        "word/document.xml" to "<w:document><w:body>" + paragraph("الفصل الأول", "Heading1") +
            paragraph(ARABIC) + paragraph("الفصل الثاني", "Titre1") + paragraph("نص آخر.") + "</w:body></w:document>",
        "word/styles.xml" to """<w:styles><w:style w:styleId="Titre1"><w:name w:val="heading 1"/></w:style></w:styles>""",
        "docProps/core.xml" to "<cp:coreProperties><dc:title>رواية</dc:title></cp:coreProperties>",
    )

    @Test fun headingsIncludingLocalizedOnesSplit() {
        val book = DocxReader.read(docx("a.docx"))
        assertEquals("رواية", book.title)
        assertEquals(listOf("الفصل الأول", "الفصل الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(ARABIC), book.chapters[0].paragraphs)
    }

    @Test fun truncatedFileIsRejected() {
        assertBroken { DocxReader.read(truncated(docx("b.docx"))) }
    }
}
