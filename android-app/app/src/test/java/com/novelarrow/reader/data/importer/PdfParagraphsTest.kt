package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfParagraphsTest {

    private fun line(text: String, row: Int, left: Float = 50f, right: Float = 350f, size: Float = 10f, rtl: Boolean = false) =
        PdfLine(text, left, right, row * 14f, size, size, rtl)

    private fun paragraphs(vararg lines: PdfLine) = PdfParagraphs.paragraphs(listOf(lines.toList()))

    @Test fun gapFontAndIndentStartParagraphs() {
        assertEquals(
            listOf("Heading", "one two", "three", "four five"),
            paragraphs(
                line("Heading", 0, right = 120f, size = 16f), line("one", 2), line("two", 3),
                line("three", 5), line("four", 6, left = 65f), line("five", 7),
            ),
        )
    }

    @Test fun arabicIndentsFromTheRight() {
        assertEquals(
            listOf("أول ثاني", "ثالث رابع"),
            paragraphs(
                line("أول", 0, right = 335f, rtl = true), line("ثاني", 1, rtl = true),
                line("ثالث", 2, right = 335f, rtl = true), line("رابع", 3, rtl = true),
            ),
        )
    }

    @Test fun aShortLineEndsAParagraphOnlyWithItsSentence() {
        val next = line("Another long line of the page that goes on", 1)
        assertEquals(2, paragraphs(line("He left.”", 0, right = 100f), next).size)
        assertEquals(1, paragraphs(line("He left", 0, right = 100f), next).size)
    }

    @Test fun hyphensJoinOnlyBeforeLowerCaseAndAcrossPages() {
        val pages = listOf(listOf(line("some-", 0), line("thing Franco-", 1)), listOf(line("German re\u00AD", 0), line("turn", 1)))
        assertEquals(listOf("something Franco-German return"), PdfParagraphs.paragraphs(pages))
    }

    @Test fun runningLinesAndPageNumbersGo() {
        val pages = (1..6).map { page ->
            listOf(
                line(if (page % 2 == 0) "رواية $page" else "Author", 0), line("text $page of ${"abcdef"[page - 1]}", 2),
                line(if (page == 3) "- ٣ -" else "$page", 40),
            )
        }
        val body = PdfParagraphs.withoutRunningLines(pages)
        assertEquals((1..6).map { listOf("text $it of ${"abcdef"[it - 1]}") }, body.map { page -> page.map { it.text } })
    }

    @Test fun aLargeNumberIsAHeading() {
        val pages = listOf(listOf(line("7", 0, size = 20f), line("body", 3), line("body two", 4)))
        assertEquals(pages, PdfParagraphs.withoutRunningLines(pages))
    }
}
