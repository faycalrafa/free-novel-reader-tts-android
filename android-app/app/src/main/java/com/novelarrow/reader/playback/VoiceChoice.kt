package com.novelarrow.reader.playback

import com.novelarrow.reader.data.model.ReaderSettings

/** The voice for [text]: the favourite of its language, else [current]. Null means the engine's default. */
internal fun chooseVoiceName(text: String, current: String?, settings: ReaderSettings?): String? =
    when (LanguageDetectionEngine.detectLanguage(text)) {
        SupportedLanguage.ARABIC -> settings?.favoriteVoiceArabic ?: current
        SupportedLanguage.FRENCH -> settings?.favoriteVoiceFrench ?: current
        SupportedLanguage.ENGLISH -> current ?: settings?.favoriteVoiceEnglish
    }
