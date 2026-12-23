package com.novelarrow.phonon.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceCatalogTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val voices by lazy { VoiceCatalog.builtIn(context) }

    @Before
    fun clearChoice() {
        PhononSettings(context).defaultVoice = null
    }

    @Test
    fun shippedCatalogueHasUniqueNamesAndKnownLocales() {
        assertEquals(107, voices.size)
        assertEquals(107, voices.map { it.name }.toSet().size)
        val allowed = setOf("en-US", "en-GB", "fr-FR", "de-DE", "es-ES", "es-MX", "pt-BR")
        assertTrue(voices.all { it.locale.toLanguageTag() in allowed })
    }

    @Test
    fun matchesThreeLetterCodes() {
        val british = voices.first { it.locale.toLanguageTag() == "en-GB" }
        assertTrue(VoiceCatalog.matches(british, "eng", "GBR"))
        assertTrue(VoiceCatalog.matches(british, "EN", "gb"))
        assertTrue(VoiceCatalog.matches(british, "en", ""))
        assertFalse(VoiceCatalog.matches(british, "eng", "USA"))
        assertFalse(VoiceCatalog.matches(british, "fra", "GBR"))
        assertFalse(VoiceCatalog.matches(british, null, null))
    }

    @Test
    fun defaultFollowsTheCountry() {
        val voice = VoiceCatalog.default(context, "en", "GB")!!
        assertEquals("en-GB", voice.locale.toLanguageTag())
        assertFalse(voice.isCharacter)
    }

    @Test
    fun chosenVoiceWinsOnlyForItsLanguage() {
        val french = voices.last { it.language == "fr" }
        PhononSettings(context).defaultVoice = french.name
        assertEquals(french.name, VoiceCatalog.default(context, "fra", "CAN")?.name)
        assertEquals("en", VoiceCatalog.default(context, "eng", "USA")?.language)
    }

    @Test
    fun unknownLanguageHasNoDefault() {
        assertNull(VoiceCatalog.default(context, "xx", ""))
        assertNull(VoiceCatalog.default(context, null, null))
    }

    @Test
    fun packVoiceNamesDoNotCollide() {
        val all = voices.map { it.name } + LanguagePacks.ALL.flatMap { it.voices }
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun norwegianIsOneLanguage() {
        val pack = LanguagePacks.ALL.first { it.code == "no" }
        val voice = PhononVoice(pack.voices.first(), pack.locale, "", false, "", pack.code)
        assertEquals("no", VoiceCatalog.engineLanguage(voice))
        assertTrue(VoiceCatalog.matches(voice, "nor", "NOR"))
    }

    @Test
    fun anotherScriptGetsAVoiceThatReadsIt() {
        val arabicText = "كانت الليلة هادئة في ساحة القصر القديمة."
        val freya = voices.first { it.name == "Freya" }
        assertEquals("no Arabic pack: the voice stays", freya, VoiceCatalog.forText(context, freya, arabicText))

        val pack = LanguagePacks.ALL.first { it.code == "ar" }
        val folder = LanguagePacks.folder(context, pack)
        assertTrue(folder.mkdirs())
        try {
            val arabic = VoiceCatalog.forText(context, freya, arabicText)
            assertEquals("ar", arabic.language)
            assertEquals(freya, VoiceCatalog.forText(context, freya, "A sentence with one word, سلام, in Arabic."))
            assertEquals(arabic, VoiceCatalog.forText(context, arabic, arabicText))
            assertEquals("en", VoiceCatalog.forText(context, arabic, "A plain English sentence.").language)
            assertEquals(arabic, VoiceCatalog.forText(context, arabic, "12345 ..."))
        } finally {
            assertTrue(folder.deleteRecursively())
        }
    }
}
