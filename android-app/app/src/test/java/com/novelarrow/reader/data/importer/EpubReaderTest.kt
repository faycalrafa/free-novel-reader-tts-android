package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val container = "META-INF/container.xml" to
        """<container><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>"""

    private fun opf(extra: String = "") = "OPS/book.opf" to """
        <package><metadata><dc:title>الكتاب</dc:title><dc:creator>كاتب</dc:creator><dc:language>ar</dc:language></metadata>
        <manifest>$extra
        <item id="c" href="cover.xhtml" media-type="application/xhtml+xml"/>
        <item id="a" href="text/a.xhtml" media-type="application/xhtml+xml"/>
        <item id="b" href="text/b.xhtml" media-type="application/xhtml+xml"/>
        <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
        </manifest>
        <spine toc="ncx"><itemref idref="c"/><itemref idref="a"/><itemref idref="b"/></spine></package>"""

    private val cover = "OPS/cover.xhtml" to "<html><body><p>Cover</p></body></html>"
    private val a = "OPS/text/a.xhtml" to
        """<html><body><h1>الفصل الأول</h1><p>$ARABIC</p><h1 id="two">الفصل الثاني</h1><p>نص ثان.</p></body></html>"""
    private val b = "OPS/text/b.xhtml" to "<html><body><p>تتمة الفصل.</p></body></html>"
    private val ncx = "OPS/toc.ncx" to """<ncx><navMap>
        <navPoint><navLabel><text>الفصل الأول</text></navLabel><content src="text/a.xhtml"/></navPoint>
        <navPoint><navLabel><text>الفصل الثاني</text></navLabel><content src="text/a.xhtml#two"/></navPoint>
        </navMap></ncx>"""

    @Test fun ncxEntriesSplitFilesAndGatherTheRest() {
        val book = EpubReader.read(zip(temp.root, "n.epub", container, opf(), cover, a, b, ncx))
        assertEquals("الكتاب", book.title)
        assertEquals("كاتب", book.author)
        assertEquals("ar", book.language)
        assertEquals(listOf("الفصل الأول", "الفصل الثاني"), book.chapters.map { it.title })
        assertEquals(listOf(ARABIC), book.chapters[0].paragraphs)
        assertEquals(listOf("نص ثان.", "تتمة الفصل."), book.chapters[1].paragraphs)
    }

    @Test fun navTopLevelEntriesWin() {
        val nav = "OPS/nav.xhtml" to """<html><body><nav epub:type="toc"><ol>
            <li><a href="text/a.xhtml">البداية</a><ol><li><a href="text/a.xhtml#two">فرع</a></li></ol></li>
            <li><a href="text/b.xhtml">النهاية</a></li></ol></nav></body></html>"""
        val item = """<item id="n" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/>"""
        val book = EpubReader.read(zip(temp.root, "v.epub", container, opf(item), cover, a, b, nav))
        assertEquals(listOf("البداية", "النهاية"), book.chapters.map { it.title })
    }

    /** Some shops write a file name with a bare percent sign, which is no valid escape. */
    @Test fun percentSignInAFileNameIsNotDamage() {
        val odd = opf().let { it.first to it.second.replace("text/b.xhtml", "text/100%.xhtml") }
        val page = "OPS/text/100%.xhtml" to b.second
        val book = EpubReader.read(zip(temp.root, "o.epub", container, odd, cover, a, page))
        assertEquals(listOf("تتمة الفصل."), book.chapters.last().paragraphs)
    }

    @Test fun withoutTocEachFileIsAChapter() {
        val book = EpubReader.read(zip(temp.root, "p.epub", container, opf(), cover, a, b))
        assertEquals(listOf("الفصل الأول", ""), book.chapters.map { it.title })
    }

    @Test fun encryptedTextIsProtectedButObfuscatedFontsAreNot() {
        fun encryption(algorithm: String, uri: String) = "META-INF/encryption.xml" to """<encryption>
            <enc:EncryptedData><enc:EncryptionMethod Algorithm="$algorithm"/>
            <enc:CipherData><enc:CipherReference URI="$uri"/></enc:CipherData></enc:EncryptedData></encryption>"""
        val locked = encryption("http://www.w3.org/2001/04/xmlenc#aes256-cbc", "OPS/text/a.xhtml")
        assertRejected(BookException.Reason.PROTECTED) {
            EpubReader.read(zip(temp.root, "l.epub", container, opf(), a, b, locked))
        }
        val fonts = encryption("http://www.idpf.org/2008/embedding", "OPS/font.otf")
        assertEquals(2, EpubReader.read(zip(temp.root, "f.epub", container, opf(), a, b, ncx, fonts)).chapters.size)
    }

    @Test fun truncatedFileIsRejected() {
        val whole = zip(temp.root, "t.epub", container, opf(), cover, a, b, ncx)
        assertBroken { EpubReader.read(truncated(whole)) }
    }
}
