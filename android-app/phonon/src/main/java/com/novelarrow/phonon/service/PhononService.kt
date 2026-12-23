package com.novelarrow.phonon.service

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import android.util.Log
import com.novelarrow.phonon.engine.EngineState
import com.novelarrow.phonon.engine.LanguagePacks
import com.novelarrow.phonon.engine.PhononEngine
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.engine.SpeedAndPitch
import com.novelarrow.phonon.engine.VoiceCatalog
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phonon as an Android text-to-speech engine. Android calls [onSynthesizeText] on one thread, one
 * request at a time, and [onStop] from another to cut the current one short.
 */
class PhononService : TextToSpeechService() {
    // Counts stops. A request is stopped once the count moves past the one it started with.
    private val stops = AtomicInteger()

    @Volatile private var language = Locale.US

    override fun onCreate() {
        // Before super: it starts the synthesis thread, which asks for the language.
        PhononEngine.prepare(this)
        super.onCreate()
    }

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        val voices = VoiceCatalog.all(this).filter { VoiceCatalog.matchesLanguage(it.locale, lang) }
        return when {
            !country.isNullOrEmpty() && voices.any { VoiceCatalog.matches(it, lang, country) } ->
                TextToSpeech.LANG_COUNTRY_AVAILABLE
            voices.isNotEmpty() -> TextToSpeech.LANG_AVAILABLE
            LanguagePacks.ALL.any { VoiceCatalog.matchesLanguage(it.locale, lang) } -> TextToSpeech.LANG_MISSING_DATA
            else -> TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        val result = onIsLanguageAvailable(lang, country, variant)
        if (result >= TextToSpeech.LANG_AVAILABLE) {
            VoiceCatalog.default(this, lang, country)?.let { language = it.locale }
        }
        return result
    }

    override fun onGetLanguage(): Array<String> {
        val locale = language
        return arrayOf(locale.isO3Language, if (locale.country.isEmpty()) "" else locale.isO3Country, "")
    }

    override fun onGetVoices(): List<Voice> = VoiceCatalog.all(this).map {
        Voice(it.name, it.locale, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_LOW, false, emptySet())
    }

    override fun onIsValidVoiceName(voiceName: String?): Int =
        if (VoiceCatalog.find(this, voiceName) != null) TextToSpeech.SUCCESS else TextToSpeech.ERROR

    override fun onLoadVoice(voiceName: String?): Int = onIsValidVoiceName(voiceName)

    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?): String? =
        VoiceCatalog.default(this, lang, country)?.name

    override fun onStop() {
        stops.incrementAndGet()
    }

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        val generation = stops.get()
        val isStopped = { stops.get() != generation }
        try {
            val voice = VoiceCatalog.find(this, request.voiceName)
                ?: VoiceCatalog.default(this, request.language, request.country)
            if (voice == null) {
                fail(callback, TextToSpeech.ERROR_INVALID_REQUEST)
                return
            }
            synthesize(voice, request, callback, isStopped)
        } catch (e: Exception) {
            Log.w(TAG, "Synthesis failed", e)
            val notLoaded = PhononEngine.state.value is EngineState.Failed
            fail(callback, if (notLoaded) TextToSpeech.ERROR_NOT_INSTALLED_YET else TextToSpeech.ERROR_SYNTHESIS)
        }
    }

    private fun synthesize(
        voice: PhononVoice,
        request: SynthesisRequest,
        callback: SynthesisCallback,
        isStopped: () -> Boolean,
    ) {
        val started = callback.start(SpeedAndPitch.SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, 1)
        if (started != TextToSpeech.SUCCESS) return
        val text = request.charSequenceText?.toString().orEmpty()
        if (text.isBlank()) {
            callback.done()
            return
        }
        val speed = SpeedAndPitch(request.speechRate / 100f, request.pitch / 100f)
        // Whole 16-bit samples only.
        val max = (callback.maxBufferSize and 1.inv()).coerceAtLeast(2)
        // False once this request is stopped or Android no longer takes its audio.
        fun send(pcm: ByteArray): Boolean {
            var at = 0
            while (at < pcm.size) {
                if (isStopped()) return false
                val count = minOf(max, pcm.size - at)
                if (callback.audioAvailable(pcm, at, count) != TextToSpeech.SUCCESS) return false
                at += count
            }
            return true
        }
        var taken = true
        PhononEngine.speak(this, VoiceCatalog.forText(this, voice, text), text, isStopped) { samples ->
            send(speed.process(samples)).also { taken = it }
        }
        if (taken && !isStopped()) send(speed.finish())
        callback.done()
    }

    /** Android only tells the app about an error once the request is done. */
    private fun fail(callback: SynthesisCallback, code: Int) {
        callback.error(code)
        callback.done()
    }

    private companion object {
        const val TAG = "PhononService"
    }
}
