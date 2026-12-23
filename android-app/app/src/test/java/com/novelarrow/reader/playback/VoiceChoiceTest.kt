package com.novelarrow.reader.playback

import com.novelarrow.reader.data.model.ReaderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceChoiceTest {

    private val english = "The dragon circled the tower twice before it landed."
    private val arabic = "كانت الليلة هادئة في ساحة القصر القديمة."
    private val french = "Elle était dans la cour avec sa lanterne, et personne ne parlait."

    @Test
    fun eachLanguageHasItsFavourite() {
        val settings = ReaderSettings(favoriteVoiceEnglish = "Alfie", favoriteVoiceArabic = "Bilal", favoriteVoiceFrench = "Lucien")
        assertEquals("Freya", chooseVoiceName(english, "Freya", settings))
        assertEquals("Alfie", chooseVoiceName(english, null, settings))
        assertEquals("Bilal", chooseVoiceName(arabic, "Freya", settings))
        assertEquals("Lucien", chooseVoiceName(french, "Freya", settings))
    }

    @Test
    fun withoutAFavouriteTheCurrentVoiceStays() {
        assertEquals("Freya", chooseVoiceName(arabic, "Freya", ReaderSettings()))
        assertNull(chooseVoiceName(english, null, null))
    }
}
