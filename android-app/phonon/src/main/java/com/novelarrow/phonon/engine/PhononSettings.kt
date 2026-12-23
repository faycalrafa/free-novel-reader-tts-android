package com.novelarrow.phonon.engine

import android.content.Context

/** The user's choices. */
class PhononSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("phonon", Context.MODE_PRIVATE)

    var defaultVoice: String?
        get() = preferences.getString(KEY_DEFAULT_VOICE, null)
        set(value) = preferences.edit().putString(KEY_DEFAULT_VOICE, value).apply()

    /** Whether the user closed the card about using the voices in BookReader. */
    var isGuideDismissed: Boolean
        get() = preferences.getBoolean(KEY_GUIDE_DISMISSED, false)
        set(value) = preferences.edit().putBoolean(KEY_GUIDE_DISMISSED, value).apply()

    private companion object {
        const val KEY_DEFAULT_VOICE = "defaultVoice"
        const val KEY_GUIDE_DISMISSED = "guideDismissed"
    }
}
