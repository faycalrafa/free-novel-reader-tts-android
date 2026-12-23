package com.novelarrow.phonon.ui

import com.novelarrow.phonon.engine.PhononVoice
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class VoiceFilterTest {
    private fun voice(name: String, tag: String, isCharacter: Boolean = false, description: String = "") =
        PhononVoice(name, Locale.forLanguageTag(tag), "female", isCharacter, description)

    private val voices = listOf(
        voice("Zoey", "en-US", description = "Playful and upbeat."),
        voice("Harriet", "en-GB", description = "Calm narrator."),
        voice("Chloe", "fr-FR", description = "Calme."),
        voice("Wizard", "en-US", isCharacter = true, description = "An old, calm wizard."),
    )

    private fun names(language: String?, isCharacters: Boolean = false, query: String = "") =
        filterVoices(voices, language, isCharacters, query).map { it.name }

    @Test
    fun languageKeepsItsCountriesAndLeavesOutCharacters() {
        assertEquals(listOf("Zoey", "Harriet"), names("en"))
        assertEquals(listOf("Chloe"), names("fr"))
    }

    @Test
    fun charactersIgnoreTheLanguage() {
        assertEquals(listOf("Wizard"), names("fr", isCharacters = true))
    }

    @Test
    fun noLanguageMeansAll() {
        assertEquals(listOf("Zoey", "Harriet", "Chloe"), names(null))
    }

    @Test
    fun queryMatchesNameOrDescriptionIgnoringCase() {
        assertEquals(listOf("Zoey"), names("en", query = " zOE "))
        assertEquals(listOf("Harriet"), names("en", query = "CALM"))
        assertEquals(emptyList<String>(), names("en", query = "wizard"))
    }
}
