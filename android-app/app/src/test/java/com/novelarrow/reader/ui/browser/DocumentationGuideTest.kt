package com.novelarrow.reader.ui.browser

import android.content.Context
import android.text.Layout
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.util.AppLanguage
import com.novelarrow.reader.util.UiLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The userscript guide follows the interface language; Arabic reads from the right and code from the left. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DocumentationGuideTest {
    private val app: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() = AppLanguage.set(app, UiLanguage.SYSTEM)

    @Test
    fun arabicGuideHasProseFromTheRightAndCodeFromTheLeft() {
        AppLanguage.set(app, UiLanguage.ARABIC)
        val context = AppLanguage.context(app)
        val view = TextView(context)
        view.showGuide(readGuide(context))
        view.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)

        assertEquals(Layout.DIR_RIGHT_TO_LEFT, directionAt(view, "مرحبًا بك"))
        // Starts with Latin letters, but it is an Arabic sentence.
        assertEquals(Layout.DIR_RIGHT_TO_LEFT, directionAt(view, "رقم إصدار السكربت"))
        assertEquals(Layout.DIR_LEFT_TO_RIGHT, directionAt(view, "const removeSelectors"))
    }

    @Test
    fun englishGuideIsShownInEnglish() {
        AppLanguage.set(app, UiLanguage.ENGLISH)
        assertTrue(readGuide(AppLanguage.context(app)).startsWith("# BookReader Userscript API"))
    }

    @Test
    fun onlyInlineCodeIsIsolated() {
        val source = "a `b` c\n```js\nx = `y`\n```\n`d`"
        assertEquals("a \u2066`b`\u2069 c\n```js\nx = `y`\n```\n\u2066`d`\u2069", isolateInlineCode(source))
    }

    private fun directionAt(view: TextView, text: String): Int {
        val start = view.text.indexOf(text)
        assertTrue("$text is not shown", start >= 0)
        return view.layout.getParagraphDirection(view.layout.getLineForOffset(start))
    }
}
