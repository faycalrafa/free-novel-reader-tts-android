package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfPageTextTest {

    private fun visual(text: String) = text.map { it.toString() }

    @Test fun visualOrderBecomesReadingOrder() {
        assertEquals("قال John 25 مرة.", logicalOrder(visual(".ةرم 25 John لاق"), rtl = true))
        assertEquals("(أهلا) ١٢٣", logicalOrder(visual("١٢٣ (الهأ)"), rtl = true))
        assertEquals("the word كتاب here", logicalOrder(visual("the word باتك here"), rtl = false))
    }

    @Test fun ligaturesStayWhole() {
        assertEquals("سلام", logicalOrder(listOf("م", "لا", "س"), rtl = true))
    }

    @Test fun onlyPresentationFormsAreNormalized() {
        assertEquals("لا", baseLetters("\uFEFB"))
        assertEquals("\u064E", baseLetters("\uFE76"))
        assertEquals("find", baseLetters("\uFB01nd"))
        assertEquals("x²…", baseLetters("x²…"))
    }
}
