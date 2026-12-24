package com.novelarrow.reader.data.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceSplitterTest {
    private fun split(text: String) = SentenceSplitter.splitIntoSentences(text)

    @Test fun arabicSentenceEnds() {
        assertEquals(listOf("أين أنت؟", "انتظرت…", "ثم عدت۔", "وصلت."), split("أين أنت؟ انتظرت… ثم عدت۔ وصلت."))
    }

    @Test fun arabicCommasAreNotSentenceEnds() {
        assertEquals(listOf("جاء، ثم ذهب؛ ولم يعد."), split("جاء، ثم ذهب؛ ولم يعد."))
    }

    @Test fun numbersStayWhole() {
        assertEquals(listOf("قيمته 3.14 تقريبا.", "نعم."), split("قيمته 3.14 تقريبا. نعم."))
        assertEquals(listOf("Pi is 3.14 today."), split("Pi is 3.14 today."))
    }

    @Test fun latinAndChineseStayAsBefore() {
        assertEquals(listOf("Wait… what?", "\"Go.\"", "Now"), split("Wait… what? \"Go.\" Now"))
        assertEquals(listOf("他走了。", "好！"), split("他走了。好！"))
        assertEquals(listOf("and then."), split("... and then."))
    }

    @Test fun arabicPlainTextLinesThatEndASentenceAreNotHeadings() {
        val lines = HtmlContentExtractor.parsePlainText("الفصل الأول\nأين أنت؟\nانتظرت…")
        assertEquals(listOf(true, false, false), lines.map { it.second })
    }
}
