package com.novelarrow.phonon

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.phonon.engine.AppLanguage
import com.novelarrow.phonon.engine.PhononSettings
import com.novelarrow.phonon.engine.UiLanguage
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
    fun overrideKeepsTheFontSize() {
        PhononSettings(context).uiLanguage = UiLanguage.ARABIC
        val override = AppLanguage.override(context)!!
        assertEquals(0f, override.fontScale)
        assertEquals("ar", override.locales[0].language)
        assertEquals("اللغة", AppLanguage.context(context).getString(R.string.language))
    }

    @Test
    fun unknownStoredValueFollowsThePhone() {
        context.getSharedPreferences("phonon", Context.MODE_PRIVATE)
            .edit().putString("uiLanguage", "KLINGON").commit()
        assertEquals(UiLanguage.SYSTEM, PhononSettings(context).uiLanguage)
    }
}
