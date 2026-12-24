package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterSplitterTest {

    @Test fun recognizesHeadingLines() {
        listOf("Chapter 12", "CHAPTER IV: Home", "Prologue", "Chapitre premier", "الفصل الأول", "فصل 3",
            "الباب الثاني", "المقدمة", "第十二章 归来").forEach { assertTrue(it, ChapterSplitter.isHeading(it)) }
        listOf("Part of the reason was fear.", "فصل الشتاء كان طويلا", "Chapters are long").forEach {
            assertFalse(it, ChapterSplitter.isHeading(it))
        }
    }

    @Test fun textWithoutHeadingsBecomesNumberedParts() {
        val chapters = ChapterSplitter.splitText(List(1000) { ARABIC }.joinToString("\n\n"))
        assertEquals(3, chapters.size)
        assertTrue(chapters.all { it.title.isEmpty() })
        assertEquals(1000, chapters.sumOf { it.paragraphs.size })
    }

    @Test fun joinsLinesWrappedAtAFixedWidth() {
        val line = "the quick brown fox jumps over the lazy dog and then keeps"
        val text = List(6) { line }.joinToString("\n") + "\nrunning.\nNext."
        assertEquals(2, ChapterSplitter.paragraphs(text).size)
    }
}
