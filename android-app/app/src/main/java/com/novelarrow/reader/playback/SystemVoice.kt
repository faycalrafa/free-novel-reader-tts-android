package com.novelarrow.reader.playback

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.util.Locale

/** Rules for reading with the voice chosen in Android's own text-to-speech settings. */
internal object SystemVoice {
    /** Stands for "the system voice" where a voice name is remembered. */
    const val APPLIED_NAME = "\u0000system"

    private const val DEFAULT_LOCALE = "tts_default_locale"

    /**
     * False when a voice cannot pronounce the script of [text] at all, such as an English voice and Arabic
     * text. Other differences keep the user's choice: a language is only guessed from the text.
     */
    fun canRead(voiceLocale: Locale?, text: String): Boolean {
        if (voiceLocale == null) return true
        val isArabicText = LanguageDetectionEngine.detectLanguage(text) == SupportedLanguage.ARABIC
        return isArabicText == (Locale(voiceLocale.language).language == "ar" || voiceLocale.language == "ara")
    }

    /** Calls [onChange] on the main thread when the default engine or language is changed in Android. */
    fun observe(context: Context, onChange: () -> Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        for (key in listOf(Settings.Secure.TTS_DEFAULT_SYNTH, DEFAULT_LOCALE)) {
            context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(key), false, observer)
        }
    }
}
