package com.novelarrow.reader.util

import android.app.NotificationManager
import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLanguageTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val arabicPhone = Locale.forLanguageTag("ar-DZ")

    @After
    fun tearDown() = AppLanguage.set(context, UiLanguage.SYSTEM)

    @Test
    fun arabicChoiceOrPhoneGivesArabicWithLatinDigits() {
        val arabic = Locale.forLanguageTag("ar-u-nu-latn")
        assertEquals(arabic, AppLanguage.localeFor(UiLanguage.ARABIC, Locale.FRANCE))
        assertEquals(arabic, AppLanguage.localeFor(UiLanguage.SYSTEM, arabicPhone))
    }

    @Test
    fun otherChoicesAreKept() {
        assertEquals(Locale.ENGLISH, AppLanguage.localeFor(UiLanguage.ENGLISH, arabicPhone))
        assertNull(AppLanguage.localeFor(UiLanguage.SYSTEM, Locale.FRANCE))
    }

    @Test
    fun overrideKeepsTheFontSizeAndSetsTheDirection() {
        AppLanguage.set(context, UiLanguage.ARABIC)
        val override = AppLanguage.override(context)!!
        assertEquals(0f, override.fontScale)
        assertEquals("ar", override.locales[0].language)
        assertEquals(View.LAYOUT_DIRECTION_RTL, override.layoutDirection)
        assertEquals("اللغة", AppLanguage.context(context).getString(R.string.settings_language))
    }

    @Test
    fun appTextFollowsTheChoice() {
        AppLanguage.set(context, UiLanguage.ENGLISH)
        assertEquals("Cancel", AppText.get(R.string.common_cancel))
        assertEquals("1 voice", AppText.plural(R.plurals.settings_voice_count, 1, 1))
        AppLanguage.set(context, UiLanguage.ARABIC)
        assertEquals("إلغاء", AppText.get(R.string.common_cancel))
        assertEquals("صوتان", AppText.plural(R.plurals.settings_voice_count, 2, 2))
        assertEquals("12 صوتًا", AppText.plural(R.plurals.settings_voice_count, 12, 12))
    }

    @Test
    fun channelsAreRenamedAndKeepTheirIds() {
        fun names() = context.getSystemService(NotificationManager::class.java).notificationChannels.associate { it.id to "${it.name}" }
        AppLanguage.set(context, UiLanguage.ENGLISH)
        val english = names()
        AppLanguage.set(context, UiLanguage.ARABIC)
        val arabic = names()
        assertEquals(setOf("novel_tts_channel", "novel_quick_toolbar_channel_v4", "bookreader_export_channel"), arabic.keys)
        assertEquals(english.keys, arabic.keys)
        assertEquals("Novel Audio Reader", english["novel_tts_channel"])
        assertEquals("قراءة الروايات", arabic["novel_tts_channel"])
    }

    @Test
    fun unknownStoredValueFollowsThePhone() {
        context.getSharedPreferences("novel_reader_prefs", Context.MODE_PRIVATE)
            .edit().putString("ui_language", "KLINGON").commit()
        assertEquals(UiLanguage.SYSTEM, AppLanguage.get(context))
    }
}
