package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfOutlineTest {

    @Test fun sortsMergesAndKeepsThePagesBefore() {
        val entries = listOf(
            OutlineEntry("الثاني", 9), OutlineEntry("Part I", 4), OutlineEntry("الأول", 4),
            OutlineEntry("nowhere", null), OutlineEntry("outside", 99),
        )
        assertEquals(
            listOf(PageRange("", 1, 3), PageRange("Part I · الأول", 4, 8), PageRange("الثاني", 9, 12)),
            PdfOutline.chapterRanges(entries, 12),
        )
    }

    @Test fun aSingleRootGivesWayToItsChildren() {
        val root = OutlineEntry("Book", 1, listOf(OutlineEntry("One", 1), OutlineEntry("Two", 3)))
        assertEquals(listOf(PageRange("One", 1, 2), PageRange("Two", 3, 5)), PdfOutline.chapterRanges(listOf(root), 5))
    }

    @Test fun anUnusableOutlineFallsBackToTenPages() {
        val samePage = listOf(OutlineEntry("a", 2), OutlineEntry("b", 2))
        val fixed = listOf(PageRange("", 1, 10), PageRange("", 11, 20), PageRange("", 21, 21))
        assertEquals(fixed, PdfOutline.chapterRanges(samePage, 21))
        assertEquals(fixed, PdfOutline.chapterRanges(emptyList(), 21))
    }
}
