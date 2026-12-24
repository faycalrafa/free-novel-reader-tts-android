package com.novelarrow.reader.playback

import android.speech.tts.Voice
import androidx.annotation.StringRes
import com.novelarrow.reader.R

/**
 * Utility helper for grouping TTS Voice models into language categories and extracting formatted metadata.
 */
object VoiceGroupingHelper {

    val SUPPORTED_LANG_CODES = setOf("en", "ar", "fr")

    fun isSupportedLanguage(locale: java.util.Locale?): Boolean {
        if (locale == null) return false
        val lang = locale.language.lowercase()
        return lang in SUPPORTED_LANG_CODES
    }

    fun filterSupportedVoices(voices: List<Voice>): List<Voice> {
        return voices.filter { isSupportedLanguage(it.locale) }
    }

    fun getVoicesForLanguage(voices: List<Voice>, supportedLanguage: SupportedLanguage): List<Voice> {
        return voices.filter { voice ->
            voice.locale?.language?.lowercase() == supportedLanguage.code
        }.sortedBy { it.name }
    }

    fun groupVoicesByLanguage(voices: List<Voice>): Map<String, List<Voice>> {
        return voices.groupBy { voice ->
            val lang = voice.locale?.displayLanguage?.trim().orEmpty()
            if (lang.isBlank()) "Other" else lang
        }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    /**
     * The name of a voice quality constant.
     */
    @StringRes
    fun qualityRes(quality: Int): Int {
        return when (quality) {
            Voice.QUALITY_VERY_HIGH -> R.string.playback_quality_very_high
            Voice.QUALITY_HIGH -> R.string.playback_quality_high
            Voice.QUALITY_NORMAL -> R.string.playback_quality_standard
            Voice.QUALITY_LOW -> R.string.playback_quality_low
            Voice.QUALITY_VERY_LOW -> R.string.playback_quality_very_low
            else -> R.string.playback_quality_standard
        }
    }

    /**
     * The name of a voice latency constant.
     */
    @StringRes
    fun latencyRes(latency: Int): Int {
        return when (latency) {
            Voice.LATENCY_VERY_LOW -> R.string.playback_latency_very_low
            Voice.LATENCY_LOW -> R.string.playback_latency_low
            Voice.LATENCY_NORMAL -> R.string.playback_latency_normal
            Voice.LATENCY_HIGH -> R.string.playback_latency_high
            Voice.LATENCY_VERY_HIGH -> R.string.playback_latency_very_high
            else -> R.string.playback_latency_normal
        }
    }
}
