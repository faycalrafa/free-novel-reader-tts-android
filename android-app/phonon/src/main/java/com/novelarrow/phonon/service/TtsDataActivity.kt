package com.novelarrow.phonon.service

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import com.novelarrow.phonon.engine.LanguagePacks
import com.novelarrow.phonon.engine.SampleTexts
import com.novelarrow.phonon.engine.VoiceCatalog
import java.util.Locale
import java.util.MissingResourceException

/** Answers what the system settings ask an engine without binding to it. */
class TtsDataActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent.action) {
            TextToSpeech.Engine.ACTION_CHECK_TTS_DATA -> checkData()
            TextToSpeech.Engine.ACTION_GET_SAMPLE_TEXT -> setResult(
                TextToSpeech.LANG_AVAILABLE,
                Intent().putExtra(
                    TextToSpeech.Engine.EXTRA_SAMPLE_TEXT,
                    SampleTexts.forLanguage(intent.getStringExtra("language")),
                ),
            )
        }
        finish()
    }

    private fun checkData() {
        val available = VoiceCatalog.all(this).mapNotNull { iso3(it.locale) }.distinct()
        val missing = LanguagePacks.ALL.filterNot { LanguagePacks.isInstalled(this, it) }
            .mapNotNull { iso3(it.locale) }
        val result = Intent()
            .putStringArrayListExtra(TextToSpeech.Engine.EXTRA_AVAILABLE_VOICES, ArrayList(available))
            .putStringArrayListExtra(TextToSpeech.Engine.EXTRA_UNAVAILABLE_VOICES, ArrayList(missing))
        setResult(TextToSpeech.Engine.CHECK_VOICE_DATA_PASS, result)
    }

    /** `eng-USA`, or `ara` for a language without a country. */
    private fun iso3(locale: Locale): String? = try {
        if (locale.country.isEmpty()) locale.isO3Language else "${locale.isO3Language}-${locale.isO3Country}"
    } catch (e: MissingResourceException) {
        Log.w("TtsDataActivity", "No ISO 3 code for $locale", e)
        null
    }
}
