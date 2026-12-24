package com.novelarrow.phonon.engine

import android.content.Context
import org.json.JSONArray
import java.util.Locale
import java.util.MissingResourceException

/** A voice as Android and BookReader see it. [name] is unique across the model and all packs. */
data class PhononVoice(
    val name: String,
    val locale: Locale,
    val gender: String,
    val isCharacter: Boolean,
    val description: String,
    val packCode: String? = null,
    val descriptionAr: String = "",
) {
    val language: String get() = locale.language
}

/** The built-in voices of `voices.json` and those of the installed packs. */
object VoiceCatalog {
    @Volatile private var cached: List<PhononVoice>? = null

    fun parse(json: String): List<PhononVoice> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            PhononVoice(
                name = item.getString("name"),
                locale = Locale.forLanguageTag(item.getString("locale")),
                gender = item.optString("gender"),
                isCharacter = item.optBoolean("character"),
                description = item.optString("description"),
                descriptionAr = item.optString("descriptionAr"),
            )
        }
    }

    fun builtIn(context: Context): List<PhononVoice> = cached
        ?: parse(context.assets.open("voices.json").bufferedReader().use { it.readText() }).also { cached = it }

    fun all(context: Context): List<PhononVoice> = builtIn(context) +
        LanguagePacks.ALL.filter { LanguagePacks.isInstalled(context, it) }.flatMap { pack ->
            pack.voices.map { PhononVoice(it, pack.locale, "", false, "", pack.code) }
        }

    fun find(context: Context, name: String?): PhononVoice? = all(context).firstOrNull { it.name == name }

    /** Whether [voice] speaks [lang], and in [country] when one is given. */
    fun matches(voice: PhononVoice, lang: String?, country: String?): Boolean =
        matchesLanguage(voice.locale, lang) && (country.isNullOrEmpty() || matchesCountry(voice.locale, country))

    /** ISO 639-1 or -3, ignoring case. */
    fun matchesLanguage(locale: Locale, lang: String?): Boolean {
        val wanted = iso3Language(lang) ?: return false
        return wanted == iso3Language(locale.language)
    }

    private fun matchesCountry(locale: Locale, country: String): Boolean {
        if (locale.country.isEmpty()) return false
        if (country.equals(locale.country, ignoreCase = true)) return true
        return try {
            country.equals(locale.isO3Country, ignoreCase = true)
        } catch (e: MissingResourceException) {
            android.util.Log.w("VoiceCatalog", "No ISO 3166 alpha-3 code for $locale", e)
            false
        }
    }

    private fun iso3Language(code: String?): String? {
        if (code.isNullOrEmpty()) return null
        return when (val lower = code.lowercase(Locale.ROOT)) {
            "fre" -> "fra"
            "ger" -> "deu"
            "dut" -> "nld"
            // Norwegian and Bokmal are one language here.
            "no", "nb", "nor", "nob" -> "nor"
            else -> try {
                Locale.forLanguageTag(lower).isO3Language.ifEmpty { null }
            } catch (e: MissingResourceException) {
                android.util.Log.w("VoiceCatalog", "Unknown language $code", e)
                null
            }
        }
    }

    /** The voice to speak [lang] with when none is named, or null if no voice speaks it. */
    fun default(context: Context, lang: String?, country: String?): PhononVoice? {
        val voices = all(context)
        val chosen = PhononSettings(context).defaultVoice
        voices.firstOrNull { it.name == chosen && matchesLanguage(it.locale, lang) }?.let { return it }
        val plain = voices.filter { !it.isCharacter }
        return plain.firstOrNull { matches(it, lang, country) }
            ?: plain.firstOrNull { matchesLanguage(it.locale, lang) }
    }

    /**
     * [voice], or a fitting default when the text is mostly in a script it cannot read: a voice and
     * text of the other script give long nonsense. Without a fitting voice, [voice] stays.
     */
    fun forText(context: Context, voice: PhononVoice, text: String): PhononVoice {
        val letters = text.filter { it.isLetter() }
        val arabic = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
        val latin = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
        val speaksArabic = voice.language == "ar"
        return when {
            !speaksArabic && arabic * 2 > letters.length -> default(context, "ar", null)
            speaksArabic && latin * 2 > letters.length -> default(context, "en", null)
            else -> null
        } ?: voice
    }

    /** The code the runtime normalizes [voice]'s text with. */
    fun engineLanguage(voice: PhononVoice): String =
        if (voice.language == "nb" || voice.language == "no") "no" else voice.language
}

/** One sentence in each language the engine speaks, English for any other. */
object SampleTexts {
    private const val ENGLISH = "This is an example of speech synthesis in English."
    private val TEXTS = mapOf(
        "en" to ENGLISH,
        "fr" to "Ceci est un exemple de synthèse vocale en français.",
        "de" to "Dies ist ein Beispiel für Sprachsynthese auf Deutsch.",
        "es" to "Este es un ejemplo de síntesis de voz en español.",
        "pt" to "Este é um exemplo de síntese de voz em português.",
        "ar" to "هذا مثال على تركيب الكلام باللغة العربية.",
        "hi" to "यह हिंदी में वाक् संश्लेषण का एक उदाहरण है।",
        "ko" to "이것은 한국어 음성 합성의 예입니다.",
        "pl" to "To jest przykład syntezy mowy w języku polskim.",
        "sv" to "Detta är ett exempel på talsyntes på svenska.",
        "fi" to "Tämä on esimerkki puhesynteesistä suomeksi.",
        "nb" to "Dette er et eksempel på talesyntese på norsk.",
        "it" to "Questo è un esempio di sintesi vocale in italiano.",
        "nl" to "Dit is een voorbeeld van spraaksynthese in het Nederlands.",
        "ja" to "これは日本語の音声合成の例です。",
    )

    /** [lang] as ISO 639-1 or -3. */
    fun forLanguage(lang: String?): String = TEXTS.entries
        .firstOrNull { VoiceCatalog.matchesLanguage(Locale.forLanguageTag(it.key), lang) }?.value ?: ENGLISH
}
