package com.novelarrow.reader.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextDirectionTest {
    @Test fun directionFollowsTheFirstLetter() {
        assertTrue(isRtl("12. «كان يا ما كان»"))
        assertFalse(isRtl("Aria قالت"))
        assertFalse(isRtl("***"))
    }

    @Test fun arabicNeedsMoreThanHalfOfTheLetters() {
        assertTrue(mostlyArabic("قرأت رواية PDF"))
        assertFalse(mostlyArabic("The word كتاب means book."))
        assertFalse(mostlyArabic("123"))
    }
}
