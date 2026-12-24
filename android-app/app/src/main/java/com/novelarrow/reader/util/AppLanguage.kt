package com.novelarrow.reader.util

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import com.novelarrow.reader.playback.AudioExportNotifications
import com.novelarrow.reader.playback.NovelAudioPlaybackService
import com.novelarrow.reader.playback.PlaybackNotificationBuilder
import com.novelarrow.reader.playback.QuickToolbarForegroundService
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The interface language the user picked. */
enum class UiLanguage { SYSTEM, ENGLISH, ARABIC }

/** Applies the chosen interface language to contexts. */
object AppLanguage {
    private const val TAG = "AppLanguage"
    private const val PREFS = "novel_reader_prefs"
    private const val KEY = "ui_language"

    // -u-nu-latn keeps the digits 0-9 in Arabic.
    private const val ARABIC_TAG = "ar-u-nu-latn"

    private val _changes = MutableStateFlow(0)

    /** Counts up when the user picks a language, for views that no activity recreates. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun get(context: Context): UiLanguage {
        val stored = prefs(context).getString(KEY, null)
        return UiLanguage.entries.firstOrNull { it.name == stored } ?: UiLanguage.SYSTEM
    }

    /** Saves [choice] and applies it outside the activities. The caller recreates its activity. */
    fun set(context: Context, choice: UiLanguage) {
        prefs(context).edit().putString(KEY, choice.name).apply()
        AppText.refresh(context)
        refreshNotifications(context)
        _changes.value++
    }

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
        val locale = localeFor(get(context), system) ?: return null
        return Configuration().apply {
            // A new Configuration has fontScale 1, which would cancel the user's font size.
            fontScale = 0f
            // Also sets the layout direction.
            setLocale(locale)
        }
    }

    /** A context in the chosen language, for views and texts made outside the activities. */
    fun context(context: Context): Context =
        override(context)?.let { context.createConfigurationContext(it) } ?: context

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Renames the channels and posts the notifications that are showing again. The tile needs nothing: it is filled each time the panel opens. */
    private fun refreshNotifications(context: Context) {
        try {
            PlaybackNotificationBuilder.createNotificationChannel(context)
            QuickToolbarForegroundService.createNotificationChannel(context)
            AudioExportNotifications.createChannel(context)
            if (QuickToolbarForegroundService.isForegroundRunning) {
                context.startService(
                    Intent(context, QuickToolbarForegroundService::class.java)
                        .setAction(QuickToolbarForegroundService.ACTION_RESTORE_TOOLBAR)
                )
            }
            NovelAudioPlaybackService.instance?.refreshTexts()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Could not refresh the notifications: ${e.message}", e)
        }
    }
}
