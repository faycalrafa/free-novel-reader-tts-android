package com.novelarrow.reader.playback

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import android.widget.Toast
import com.novelarrow.reader.util.AppLogger
import java.util.Locale

/**
 * Robust wrapper for Android TextToSpeech engine with AudioAttributes, safe language
 * autodetection and override, and utterance chunking to prevent silent synthesis limits.
 */
class TtsManager(
    private val context: Context,
    initialEnginePackage: String? = null,
    private val onInitComplete: (Boolean) -> Unit
) {
    constructor(context: Context, onInitComplete: (Boolean) -> Unit) : this(context, null, onInitComplete)

    private var tts: TextToSpeech? = null
    var isInitialized: Boolean = false
        private set

    /** The engine asked for; null is Android's default one. */
    var currentEnginePackage: String? = initialEnginePackage
        private set
    private var currentRate: Float = 1.0f
    private var currentPitch: Float = 1.0f
    private var languageOverride: Locale? = null
    private var activeCustomVoice: Voice? = null

    private val voiceCatalog = VoiceCatalog { tts }

    /** Name last given to [setVoiceByName], while the engine still uses the voice it stands for. */
    private var appliedVoiceName: String? = null
    private var isVoiceApplied = false

    /** The engine this object is connected to when the system default is used. */
    private var startedDefaultEngine: String? = null

    /** Speaks with the voice set in Android's text-to-speech settings; voice names given here are ignored. */
    var followSystemVoice = false
        set(value) {
            if (field == value) return
            field = value
            isVoiceApplied = false
        }

    /** Callbacks get the paragraph index and the epoch passed to [speak]. */
    var onParagraphStart: ((index: Int, epoch: Int) -> Unit)? = null
    var onParagraphDone: ((index: Int, epoch: Int) -> Unit)? = null
    var onError: ((index: Int, epoch: Int, error: String) -> Unit)? = null
    var onPreviewDone: (() -> Unit)? = null

    init {
        initializeEngine(initialEnginePackage)
    }

    private fun initializeEngine(enginePackage: String?, callback: ((Boolean) -> Unit)? = null) {
        currentEnginePackage = enginePackage
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                try {
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                    tts?.setAudioAttributes(audioAttributes)
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed to set AudioAttributes: ${e.message}", e)
                }
                voiceCatalog.reset()
                isVoiceApplied = false
                configureLanguageSafely()
                isInitialized = true
                startedDefaultEngine = tts?.defaultEngine
                setupProgressListener()
                tts?.setSpeechRate(currentRate)
                tts?.setPitch(currentPitch)
                activeCustomVoice?.let { voice ->
                    try {
                        tts?.voice = voice
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed to re-assert voice ${voice.name} after engine init: ${e.message}", e)
                    }
                }
                val activePkg = enginePackage ?: tts?.defaultEngine ?: "System Default"
                AppLogger.i(TAG, "TTS engine initialized successfully: $activePkg")
                onInitComplete(true)
                callback?.invoke(true)
            } else {
                isInitialized = false
                AppLogger.e(TAG, "Failed to initialize TTS engine: ${enginePackage ?: "System Default"} (status: $status)")
                onInitComplete(false)
                callback?.invoke(false)
            }
        }

        try {
            tts = if (!enginePackage.isNullOrBlank()) {
                TextToSpeech(context, listener, enginePackage)
            } else {
                TextToSpeech(context, listener)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Exception creating TextToSpeech for engine $enginePackage: ${e.message}", e)
            isInitialized = false
            onInitComplete(false)
            callback?.invoke(false)
        }
    }

    fun setEngine(enginePackage: String?, onComplete: ((Boolean) -> Unit)? = null) {
        if (enginePackage == currentEnginePackage && isInitialized) {
            onComplete?.invoke(true)
            return
        }
        AppLogger.i(TAG, "Switching TTS engine from $currentEnginePackage to $enginePackage")
        try {
            stop()
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error shutting down previous TTS engine: ${e.message}", e)
        }
        initializeEngine(enginePackage, onComplete)
    }

    fun getActiveEnginePackage(): String? = currentEnginePackage ?: tts?.defaultEngine

    fun setLanguageOverride(locale: Locale?) {
        languageOverride = locale
        isVoiceApplied = false
        if (locale != null && isInitialized) {
            try {
                if ((tts?.isLanguageAvailable(locale) ?: -1) >= TextToSpeech.LANG_AVAILABLE) {
                    tts?.language = locale
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to apply language override: ${e.message}")
            }
        }
    }

    /**
     * Safely selects an available language for the TTS engine, falling back cleanly
     * without hardcoding Locale.getDefault() if unsupported.
     */
    fun configureLanguageSafely(targetText: String? = null) {
        val t = tts ?: return
        try {
            // 0. Manual language override if set
            languageOverride?.let { override ->
                if (t.isLanguageAvailable(override) >= TextToSpeech.LANG_AVAILABLE) {
                    t.language = override
                    return
                }
            }

            // 1. If text is provided, detect language dynamically
            if (!targetText.isNullOrBlank()) {
                val detected = LanguageDetectionEngine.detectLanguage(targetText)
                if (t.isLanguageAvailable(detected.locale) >= TextToSpeech.LANG_AVAILABLE) {
                    t.language = detected.locale
                    return
                }
            }

            // 2. Try default system locale if available
            val defaultLocale = Locale.getDefault()
            if (t.isLanguageAvailable(defaultLocale) >= TextToSpeech.LANG_AVAILABLE) {
                t.language = defaultLocale
                return
            }

            // 3. Fallback to English US
            if (t.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE) {
                t.language = Locale.US
                return
            }

            // 4. Fallback to first available language from available voices
            val voiceLocale = t.voices?.mapNotNull { it.locale }?.firstOrNull {
                t.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE
            }
            if (voiceLocale != null) {
                t.language = voiceLocale
            }
        } catch (e: Exception) {
            Log.w(TAG, "Safe language configuration error: ${e.message}")
        }
    }

    /** `para_{index}_{epoch}` or `chunk_{index}_{chunk}_{total}_{epoch}`; an epoch is one filling of the queue. */
    private data class UtteranceId(val index: Int, val chunk: Int, val total: Int, val epoch: Int) {
        override fun toString() =
            if (total == 1) "para_${index}_$epoch" else "chunk_${index}_${chunk}_${total}_$epoch"

        companion object {
            fun parse(id: String?): UtteranceId? {
                val parts = id?.split("_") ?: return null
                val numbers = parts.drop(1).map { it.toIntOrNull() ?: return null }
                return when {
                    parts[0] == "para" && numbers.size == 2 -> UtteranceId(numbers[0], 0, 1, numbers[1])
                    parts[0] == "chunk" && numbers.size == 4 -> UtteranceId(numbers[0], numbers[1], numbers[2], numbers[3])
                    else -> null
                }
            }
        }
    }

    private fun setupProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val id = UtteranceId.parse(utteranceId) ?: return
                if (id.chunk == 0) onParagraphStart?.invoke(id.index, id.epoch)
            }

            override fun onDone(utteranceId: String?) {
                if (finishPreview(utteranceId, "done")) return
                val id = UtteranceId.parse(utteranceId) ?: return
                if (id.chunk == id.total - 1) onParagraphDone?.invoke(id.index, id.epoch)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = reportError(utteranceId, "Playback error")

            override fun onError(utteranceId: String?, errorCode: Int) = reportError(utteranceId, "Error code $errorCode")

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                AppLogger.d(TAG, "Utterance $utteranceId stopped (interrupted: $interrupted)")
            }

            private fun reportError(utteranceId: String?, error: String) {
                if (finishPreview(utteranceId, error)) return
                val id = UtteranceId.parse(utteranceId)
                if (id == null) AppLogger.w(TAG, "$error for unknown utterance $utteranceId")
                else onError?.invoke(id.index, id.epoch, error)
            }

            private fun finishPreview(utteranceId: String?, outcome: String): Boolean {
                if (utteranceId?.startsWith("preview_") != true) return false
                AppLogger.d(TAG, "Voice preview $utteranceId: $outcome")
                onPreviewDone?.invoke()
                return true
            }
        })
    }

    fun speak(
        index: Int,
        text: String,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        queueMode: Int = TextToSpeech.QUEUE_FLUSH,
        epoch: Int = 0
    ) {
        if (!isInitialized) return
        val customVoice = activeCustomVoice
        if (customVoice == null) {
            configureLanguageSafely(text)
        } else if (followSystemVoice && !SystemVoice.canRead(customVoice.locale, text)) {
            isVoiceApplied = false
            configureLanguageSafely(text)
        } else if (!isVoiceApplied) {
            // Set again only when something else changed the engine's voice: every engine call here delays speech.
            try {
                tts?.voice = customVoice
                isVoiceApplied = true
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to re-assert custom voice ${customVoice.name}: ${e.message}", e)
            }
        }
        tts?.setSpeechRate(rate)
        tts?.setPitch(pitch)

        val maxInputLength = try {
            TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(500)
        } catch (_: Exception) {
            3900
        }
        val safeMaxLen = minOf(maxInputLength, 3500)

        val chunks = SpeechTextChunker.split(text, safeMaxLen)
        for (i in chunks.indices) {
            val chunk = chunks[i]
            val utteranceId = UtteranceId(index, i, chunks.size, epoch).toString()
            val effectiveQueueMode = if (i == 0) queueMode else TextToSpeech.QUEUE_ADD
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }
            tts?.speak(chunk, effectiveQueueMode, params, utteranceId)
        }
    }

    fun stop() {
        tts?.stop()
    }

    fun isSpeaking(): Boolean {
        return isInitialized && tts?.isSpeaking == true
    }

    fun setRate(rate: Float) {
        currentRate = rate
        if (isInitialized) {
            tts?.setSpeechRate(rate)
        }
    }

    fun setPitch(pitch: Float) {
        currentPitch = pitch
        if (isInitialized) {
            tts?.setPitch(pitch)
        }
    }

    fun setVoiceByName(voiceName: String?) {
        if (followSystemVoice) return applySystemVoice()
        if (isVoiceApplied && voiceName == appliedVoiceName) return
        isVoiceApplied = false
        if (voiceName == null) {
            activeCustomVoice = null
            try {
                tts?.defaultVoice?.let { tts?.voice = it }
                configureLanguageSafely()
                markVoiceApplied(null)
                AppLogger.d(TAG, "Reset voice to system default voice")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to reset voice to default: ${e.message}", e)
            }
            return
        }
        val voice = voiceCatalog.find(voiceName)

        if (voice != null) {
            activeCustomVoice = voice
            // Apply locale first, then set explicit voice so setLanguage does not reset voice
            try {
                voice.locale?.let { loc ->
                    if ((tts?.isLanguageAvailable(loc) ?: -1) >= TextToSpeech.LANG_AVAILABLE) {
                        tts?.language = loc
                    }
                }
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to apply locale for voice ${voice.name}: ${e.message}", e)
            }
            try {
                tts?.voice = voice
                markVoiceApplied(voiceName)
                AppLogger.d(TAG, "Applied active voice: ${voice.name}")
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to apply voice ${voice.name}: ${e.message}", e)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(context, "Failed to activate voice \"${voice.name}\"", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            activeCustomVoice = null
            AppLogger.d(TAG, "Voice \"$voiceName\" not found in available voices; maintaining default engine voice.")
        }
    }

    private fun applySystemVoice() {
        if (isVoiceApplied && appliedVoiceName == SystemVoice.APPLIED_NAME) return
        try {
            val voice = tts?.defaultVoice
            activeCustomVoice = voice
            if (voice != null) tts?.voice = voice
            markVoiceApplied(SystemVoice.APPLIED_NAME)
            AppLogger.i(TAG, "Using the system voice: ${voice?.name ?: "engine default"}")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to use the system voice: ${e.message}", e)
        }
    }

    /** Asks Android again which voice is the default. Starts the new engine if that changed too. */
    fun refreshSystemVoice(onEngineChanged: (Boolean) -> Unit) {
        if (!followSystemVoice || !isInitialized) return
        isVoiceApplied = false
        if (currentEnginePackage == null && tts?.defaultEngine != startedDefaultEngine) {
            isInitialized = false
            setEngine(null, onEngineChanged)
        }
    }

    fun systemVoice(): Voice? = try {
        tts?.defaultVoice
    } catch (e: Exception) {
        AppLogger.w(TAG, "Failed to read the system voice: ${e.message}", e)
        null
    }

    private fun markVoiceApplied(voiceName: String?) {
        appliedVoiceName = voiceName
        isVoiceApplied = isInitialized
    }

    fun speakPreview(voice: Voice, sampleText: String) {
        if (!isInitialized || tts == null) {
            AppLogger.w(TAG, "Cannot speak preview: TTS engine not initialized")
            onPreviewDone?.invoke()
            return
        }
        isVoiceApplied = false
        try {
            // Stop current speech cleanly with QUEUE_FLUSH
            tts?.stop()

            // 1. Safely set locale FIRST so setLanguage does not overwrite voice
            try {
                voice.locale?.let { loc ->
                    if ((tts?.isLanguageAvailable(loc) ?: -1) >= TextToSpeech.LANG_AVAILABLE) {
                        tts?.language = loc
                    }
                }
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to apply locale ${voice.locale} for preview: ${e.message}", e)
            }

            // 2. Safely set the preview voice AFTER setting language
            try {
                tts?.voice = voice
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to apply voice ${voice.name} for preview: ${e.message}", e)
            }

            val utteranceId = "preview_${voice.name}"
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }
            val res = tts?.speak(sampleText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (res != TextToSpeech.SUCCESS) {
                AppLogger.w(TAG, "TTS speakPreview returned status $res for voice ${voice.name}")
                onPreviewDone?.invoke()
            } else {
                AppLogger.d(TAG, "Speaking preview for voice ${voice.name}: \"$sampleText\"")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error playing preview for voice ${voice.name}: ${e.message}", e)
            onPreviewDone?.invoke()
        }
    }

    fun stopPreview() {
        try {
            tts?.stop()
            onPreviewDone?.invoke()
            AppLogger.d(TAG, "Voice preview stopped cleanly")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error stopping voice preview: ${e.message}", e)
        }
    }

    fun getDefaultEngineName(): String? {
        return try {
            tts?.defaultEngine
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to query default TTS engine: ${e.message}", e)
            null
        }
    }

    fun getEngines(): List<TextToSpeech.EngineInfo> {
        return try {
            tts?.engines ?: emptyList()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to query TTS engines: ${e.message}", e)
            emptyList()
        }
    }

    fun setLanguage(locale: Locale) {
        isVoiceApplied = false
        if (isInitialized && (tts?.isLanguageAvailable(locale) ?: -1) >= TextToSpeech.LANG_AVAILABLE) {
            tts?.language = locale
        }
    }

    fun getAvailableVoices(): List<Voice> = voiceCatalog.voices()

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    companion object {
        private const val TAG = "TtsManager"

        fun getSampleTextForLocale(locale: Locale?): String = VoiceCatalog.sampleTextForLocale(locale)
    }
}
