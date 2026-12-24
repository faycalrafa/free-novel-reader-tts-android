package com.novelarrow.reader.data.model

import com.novelarrow.reader.data.importer.BookNames
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DisplayTitleTest {

    private fun chapter(title: String) = Chapter(id = "c", novelId = "n", title = title, fileUri = "/c.html", orderIndex = 0)

    @Test
    fun fileNumberIsLeftOutWhenSomethingRemains() {
        val shown = mapOf(
            "0001 - الفصل الأول - القرية" to "الفصل الأول - القرية",
            "0012 - Chapter 12" to "Chapter 12",
            "0001 - 0002 - Twice" to "0002 - Twice",
            "0001 - " to "0001 - ",
            "0001" to "0001",
            "01 - Chapter One" to "01 - Chapter One",
            "10001 - Night" to "10001 - Night",
            "Part 0001 - Start" to "Part 0001 - Start",
            "1984 -Orwell" to "1984 -Orwell"
        )
        for ((title, expected) in shown) assertEquals(expected, chapter(title).displayTitle)
    }

    @Test
    fun displayTitleIsNotStored() {
        assertFalse(Json.encodeToString(chapter("0001 - One")).contains("displayTitle"))
    }

    @Test
    fun colonOfAChapterTitleBecomesADash() {
        assertEquals("0001 - الفصل الأول - القرية.html", BookNames.chapterFile(0, "الفصل الأول: القرية", "x"))
        assertEquals("0002 - A - B.html", BookNames.chapterFile(1, "A : B", "x"))
        assertEquals("0003 - Part 3.html", BookNames.chapterFile(2, ":", "Part 3"))
    }
}
