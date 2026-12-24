package com.novelarrow.phonon.engine

import android.content.Context
import com.novelarrow.phonon.studio.AudioFormat

/** The user's choices. */
class PhononSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("phonon", Context.MODE_PRIVATE)

    var defaultVoice: String?
        get() = preferences.getString(KEY_DEFAULT_VOICE, null)
        set(value) = preferences.edit().putString(KEY_DEFAULT_VOICE, value).apply()

    /** The language of the app's own screens. */
    var uiLanguage: UiLanguage
        get() {
            val stored = preferences.getString(KEY_UI_LANGUAGE, null)
            return UiLanguage.entries.firstOrNull { it.name == stored } ?: UiLanguage.SYSTEM
        }
        set(value) = preferences.edit().putString(KEY_UI_LANGUAGE, value.name).apply()

    /** Whether the user closed the card about using the voices in BookReader. */
    var isGuideDismissed: Boolean
        get() = preferences.getBoolean(KEY_GUIDE_DISMISSED, false)
        set(value) = preferences.edit().putBoolean(KEY_GUIDE_DISMISSED, value).apply()

    var studioVoice: String?
        get() = preferences.getString(KEY_STUDIO_VOICE, null)
        set(value) = preferences.edit().putString(KEY_STUDIO_VOICE, value).apply()

    var studioSpeed: Float
        get() = preferences.getFloat(KEY_STUDIO_SPEED, 1f)
        set(value) = preferences.edit().putFloat(KEY_STUDIO_SPEED, value).apply()

    var studioFormat: AudioFormat
        get() {
            val stored = preferences.getString(KEY_STUDIO_FORMAT, null)
            return AudioFormat.entries.firstOrNull { it.name == stored } ?: AudioFormat.MP3
        }
        set(value) = preferences.edit().putString(KEY_STUDIO_FORMAT, value.name).apply()

    private companion object {
        const val KEY_STUDIO_VOICE = "studioVoice"
        const val KEY_STUDIO_SPEED = "studioSpeed"
        const val KEY_STUDIO_FORMAT = "studioFormat"
        const val KEY_DEFAULT_VOICE = "defaultVoice"
        const val KEY_UI_LANGUAGE = "uiLanguage"
        const val KEY_GUIDE_DISMISSED = "guideDismissed"
    }
}
