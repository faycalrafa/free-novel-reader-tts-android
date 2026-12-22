package com.novelarrow.reader.playback

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.novelarrow.reader.util.AppLogger
import java.util.Locale

/** The voices of the current engine, asked for once per engine start because the engine answers slowly. */
internal class VoiceCatalog(private val ttsProvider: () -> TextToSpeech?) {

    @Volatile
    private var cached: List<Voice>? = null

    fun voices(): List<Voice> {
        cached?.let { return it }
        val loaded = try {
            ttsProvider()?.voices?.toList().orEmpty()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to load the voice list: ${e.message}", e)
            emptyList()
        }
        // An engine that is still starting answers with nothing; ask it again next time.
        if (loaded.isNotEmpty()) cached = loaded
        return loaded
    }

    fun find(voiceName: String): Voice? {
        val voices = voices()
        return voices.firstOrNull { it.name == voiceName }
            ?: voices.firstOrNull { it.name.equals(voiceName, ignoreCase = true) }
            ?: voices.firstOrNull { it.name.contains(voiceName, ignoreCase = true) }
    }

    fun reset() {
        cached = null
    }

    companion object {
        private const val TAG = "VoiceCatalog"

        /**
         * Returns a localized sample phrase tailored to the voice's locale for audio preview.
         */
        fun sampleTextForLocale(locale: Locale?): String {
            if (locale == null) return "Testing Text to Speech voice preview."
            val lang = locale.language.lowercase().trim()
            return when {
                lang == "en" || lang == "eng" -> "This is a voice sample for BookReader."
                lang == "ar" || lang == "ara" -> "هذا نموذج صوتي لتطبيق قارئ الروايات."
                lang == "ja" || lang == "jpn" -> "これは音声プレビューです。"
                lang == "zh" || lang == "zho" || lang == "chi" -> "这是语音预览示例。"
                lang == "es" || lang == "spa" -> "Esta es una muestra de voz."
                lang == "fr" || lang == "fra" || lang == "fre" -> "Ceci est un échantillon vocal."
                lang == "de" || lang == "deu" || lang == "ger" -> "Dies ist ein Sprachbeispiel."
                locale.displayLanguage.equals("Arabic", ignoreCase = true) -> "هذا نموذج صوتي لتطبيق قارئ الروايات."
                locale.displayLanguage.equals("English", ignoreCase = true) -> "This is a voice sample for BookReader."
                locale.displayLanguage.equals("Japanese", ignoreCase = true) -> "これは音声プレビューです。"
                locale.displayLanguage.equals("Chinese", ignoreCase = true) -> "这是语音预览示例。"
                locale.displayLanguage.equals("Spanish", ignoreCase = true) -> "Esta es una muestra de voz."
                locale.displayLanguage.equals("French", ignoreCase = true) -> "Ceci est un échantillon vocal."
                locale.displayLanguage.equals("German", ignoreCase = true) -> "Dies ist ein Sprachbeispiel."
                else -> "Testing Text to Speech voice preview."
            }
        }
    }
}
