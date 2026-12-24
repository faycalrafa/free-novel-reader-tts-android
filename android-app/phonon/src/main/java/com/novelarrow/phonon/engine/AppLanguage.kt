package com.novelarrow.phonon.engine

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** The interface language the user picked. */
enum class UiLanguage { SYSTEM, ENGLISH, ARABIC }

/** Applies the chosen interface language to contexts. */
object AppLanguage {
    // -u-nu-latn keeps the digits 0-9 in Arabic.
    private const val ARABIC_TAG = "ar-u-nu-latn"

    /** The locale to force, or null to leave the phone's own. */
    fun localeFor(choice: UiLanguage, systemLocale: Locale): Locale? = when {
        choice == UiLanguage.ENGLISH -> Locale.ENGLISH
        choice == UiLanguage.ARABIC || systemLocale.language == "ar" -> Locale.forLanguageTag(ARABIC_TAG)
        else -> null
    }

    /** The language that names of languages and countries are written in, to match the texts. */
    fun displayLocale(interfaceLocale: Locale): Locale =
        if (interfaceLocale.language == "ar") interfaceLocale else Locale.ENGLISH

    /** What to change in [context]'s configuration, or null for nothing. */
    fun override(context: Context): Configuration? {
        val system = Resources.getSystem().configuration.locales[0]
        val locale = localeFor(PhononSettings(context).uiLanguage, system) ?: return null
        return Configuration().apply {
            // A new Configuration has fontScale 1, which would cancel the user's font size.
            fontScale = 0f
            // Also sets the layout direction.
            setLocale(locale)
        }
    }

    /** A context in the chosen language, for texts made outside the activity. */
    fun context(context: Context): Context =
        override(context)?.let { context.createConfigurationContext(it) } ?: context
}
