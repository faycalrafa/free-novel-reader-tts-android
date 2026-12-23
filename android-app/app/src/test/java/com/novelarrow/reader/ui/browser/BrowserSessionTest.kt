package com.novelarrow.reader.ui.browser

import android.app.Application
import android.os.Looper
import android.widget.FrameLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** One page for two screens: it moves, is never loaded twice, and lives as long as somebody needs it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserSessionTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val phone = Any()
    private val car = Any()
    private val viewModel by lazy { BrowserSession.viewModel(app) }

    @After
    fun tearDown() {
        BrowserSession.release(phone)
        BrowserSession.release(car)
    }

    private fun attach(kind: BrowserScreenKind) =
        FrameLayout(app).also { BrowserSession.attach(kind, it, app, viewModel) }

    @Test
    fun thePageMovesBetweenPhoneAndCarWithoutLoadingAgain() {
        BrowserSession.retain(phone)
        val phoneView = attach(BrowserScreenKind.PHONE)
        val page = BrowserSession.currentWebView()!!
        BrowserSession.retain(car)
        val carView = attach(BrowserScreenKind.CAR)
        assertSame(page, BrowserSession.currentWebView())
        assertSame(carView, page.parent)
        assertEquals(BrowserScreenKind.CAR, BrowserSession.shownOn)

        BrowserSession.showOn(BrowserScreenKind.PHONE, viewModel)
        assertSame(phoneView, page.parent)
        BrowserSession.showOn(BrowserScreenKind.CAR, viewModel)
        BrowserSession.detach(BrowserScreenKind.CAR, carView, viewModel)
        assertSame("back on the phone when the car lets go", phoneView, page.parent)
    }

    @Test
    fun thePageLivesOnWhileTheCarShowsAnotherApp() {
        BrowserSession.retain(car)
        val first = attach(BrowserScreenKind.CAR)
        val page = BrowserSession.currentWebView()!!
        BrowserSession.detach(BrowserScreenKind.CAR, first, viewModel)
        assertSame("needed for the next chapter", page, BrowserSession.currentWebView())
        assertNull(BrowserSession.shownOn)

        // What the page is told to do still reaches it.
        viewModel.navigateTo("https://example.com/next")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("https://example.com/next", shadowOf(page).lastLoadedUrl)

        assertSame(attach(BrowserScreenKind.CAR), page.parent)
        assertSame(page, BrowserSession.currentWebView())
    }

    @Test
    fun everythingEndsWithTheLastScreen() {
        BrowserSession.retain(phone)
        BrowserSession.retain(car)
        attach(BrowserScreenKind.CAR)
        val before = viewModel
        val page = BrowserSession.currentWebView()!!
        BrowserSession.release(phone)
        assertSame(page, BrowserSession.currentWebView())
        BrowserSession.release(car)
        assertNull(BrowserSession.currentWebView())
        assertTrue(shadowOf(page).wasDestroyCalled())
        assertNotSame(before, BrowserSession.viewModel(app))
    }

    @Test
    fun rotationKeepsTheBrowserState() {
        BrowserSession.retain(phone)
        val before = viewModel
        BrowserSession.release(phone, isRecreated = true)
        assertSame(before, BrowserSession.viewModel(app))
    }
}
