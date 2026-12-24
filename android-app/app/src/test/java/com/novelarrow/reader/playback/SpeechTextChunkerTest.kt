package com.novelarrow.reader.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTextChunkerTest {
    @Test fun cutsAtArabicSentenceEnds() {
        assertEquals(listOf("أين ذهبت يا سلمى؟", "لا أعرف الطريق"), SpeechTextChunker.split("أين ذهبت يا سلمى؟ لا أعرف الطريق", 24))
    }

    @Test fun cutsAtArabicCommaWithoutSentenceEnd() {
        assertEquals(listOf("دخل الرجل البيت،", "وجلس قرب النافذة"), SpeechTextChunker.split("دخل الرجل البيت، وجلس قرب النافذة", 24))
    }

    @Test fun doesNotCutInsideANumber() {
        assertEquals(listOf("النسبة هي", "3.14159 تقريبا"), SpeechTextChunker.split("النسبة هي 3.14159 تقريبا", 16))
    }
}
