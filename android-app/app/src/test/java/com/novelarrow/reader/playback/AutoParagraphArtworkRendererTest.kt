package com.novelarrow.reader.playback

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Arrays
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AutoParagraphArtworkRendererTest {

    @Before
    fun setUp() {
        AutoParagraphArtworkRenderer.clearCacheForTesting()
    }

    private fun sampleInput(
        previous: String = "The night wind swept across the silent courtyard as lanterns flickered.",
        current: String = "Aria stepped forward and opened the sealed letter bearing the royal crest.",
        next: String = "Inside, a single sentence warned her not to trust the council at dawn.",
        speed: String = "1.0x"
    ) = AutoParagraphCardInput(
        novelTitle = "The Glass Citadel",
        chapterTitle = "Chapter 12: Sealed Orders",
        previousParagraph = previous,
        currentParagraph = current,
        nextParagraph = next,
        progressFooter = "¶ 4/28",
        speedLabel = speed
    )

    @Test
    fun render_returns512BitmapAndNonEmptyJpegBytes() {
        val result = AutoParagraphArtworkRenderer.render(sampleInput())

        assertEquals(512, result.bitmap.width)
        assertEquals(512, result.bitmap.height)
        assertTrue(result.jpegBytes.isNotEmpty())
        assertEquals(0xFF.toByte(), result.jpegBytes[0])
        assertEquals(0xD8.toByte(), result.jpegBytes[1])
    }

    @Test
    fun render_identicalInputReturnsCachedInstance() {
        val input = sampleInput()
        val first = AutoParagraphArtworkRenderer.render(input)
        val cached = AutoParagraphArtworkRenderer.getCached(input)
        val second = AutoParagraphArtworkRenderer.render(input.copy())

        assertSame(first, cached)
        assertSame(first, second)
    }

    @Test
    fun render_changingCurrentParagraphOrSpeedInvalidatesCache() {
        val base = sampleInput()
        val first = AutoParagraphArtworkRenderer.render(base)

        val changedParagraph = AutoParagraphArtworkRenderer.render(
            base.copy(currentParagraph = "A different current paragraph takes the spotlight.")
        )
        assertNotSame(first, changedParagraph)

        val changedSpeed = AutoParagraphArtworkRenderer.render(
            base.copy(
                currentParagraph = "A different current paragraph takes the spotlight.",
                speedLabel = "1.5x"
            )
        )
        assertNotSame(changedParagraph, changedSpeed)
    }

    @Test
    fun render_blankBoundariesLongParagraphAndRtlRenderSafely() {
        val blankBounds = AutoParagraphArtworkRenderer.render(
            sampleInput(previous = "", next = "")
        )
        assertEquals(512, blankBounds.bitmap.width)
        assertTrue(blankBounds.jpegBytes.isNotEmpty())

        val longText = "Long narrative sentence repeating with details. ".repeat(35)
        assertTrue(longText.length >= 1500)
        val longResult = AutoParagraphArtworkRenderer.render(
            sampleInput(previous = longText, current = longText, next = longText)
        )
        assertEquals(512, longResult.bitmap.width)
        assertTrue(longResult.jpegBytes.isNotEmpty())

        val rtlResult = AutoParagraphArtworkRenderer.render(
            sampleInput(
                previous = "كانت الليلة هادئة في ساحة القصر القديمة.",
                current = "فتحت أريا الرسالة المختومة وقرأت التحذير المكتوب بعناية.",
                next = "في الصباح، تغير كل شيء في المدينة."
            )
        )
        assertEquals(512, rtlResult.bitmap.width)
        assertTrue(rtlResult.jpegBytes.isNotEmpty())
    }

    @Test
    fun renderAnimatedFrame_allThemesProduceValid512JpegsAndDistinctFromStatic() {
        for (theme in MediaCardAnimationTheme.entries) {
            val input = sampleInput().copy(animationTheme = theme)
            val staticArt = AutoParagraphArtworkRenderer.render(input)
            val animated = AutoParagraphArtworkRenderer.renderAnimatedFrame(input, 3.5f)

            assertEquals("Width mismatch for $theme", 512, animated.bitmap.width)
            assertEquals("Height mismatch for $theme", 512, animated.bitmap.height)
            assertTrue("Empty bytes for $theme", animated.jpegBytes.isNotEmpty())
            assertEquals(0xFF.toByte(), animated.jpegBytes[0])
            assertEquals(0xD8.toByte(), animated.jpegBytes[1])
            if (theme != MediaCardAnimationTheme.NONE) {
                assertFalse(
                    "Animated frame should differ from static card for $theme",
                    Arrays.equals(staticArt.jpegBytes, animated.jpegBytes)
                )
            }
        }
    }

    @Test
    fun renderAnimatedFrame_drawsIntoTheGivenBitmap() {
        val input = sampleInput().copy(animationTheme = MediaCardAnimationTheme.EMBERS)
        val fresh = AutoParagraphArtworkRenderer.renderAnimatedFrame(input, 4f)
        val old = AutoParagraphArtworkRenderer.renderAnimatedFrame(input, 1f)
        val reused = AutoParagraphArtworkRenderer.renderAnimatedFrame(input, 4f, old.bitmap)

        assertSame(old.bitmap, reused.bitmap)
        assertTrue(fresh.bitmap.sameAs(reused.bitmap))
    }

    @Test
    fun palettes_keepTextReadable() {
        for (theme in MediaCardAnimationTheme.entries) {
            val p = MediaCardPalettes.paletteFor(theme)
            assertTrue("$theme card", contrast(p.currentTextColor, p.cardFillColor) >= 4.5)
            for (color in listOf(p.mutedTextColor, p.headerColor, p.accentColor)) {
                assertTrue("$theme page", contrast(color, p.bgColor) >= 4.5)
            }
        }
    }

    private fun contrast(a: Int, b: Int): Double {
        val x = Color.luminance(a) + 0.05
        val y = Color.luminance(b) + 0.05
        return maxOf(x, y) / minOf(x, y)
    }

    // --- CardAnimationController ---

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val power = app.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val rendered = AtomicInteger()
    private val shown = mutableListOf<Bitmap>()

    @Volatile
    private var shownBitmap: Bitmap? = null

    private val controller by lazy {
        CardAnimationController(
            context = app,
            scope = scope,
            shownBitmap = { shownBitmap },
            render = { _, _, reuse ->
                rendered.incrementAndGet()
                RenderedArtwork(reuse ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), ByteArray(0))
            },
            onFrame = { _, frame ->
                assertNotSame("drew on the shown bitmap", shownBitmap, frame.bitmap)
                shownBitmap = frame.bitmap
                shown += frame.bitmap
            }
        )
    }

    @After
    fun tearDown() = scope.cancel()

    private fun waitForFrames(count: Int): Boolean {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(CardAnimationController.FRAME_INTERVAL_MS))
            if (shown.size >= count) return true
            Thread.sleep(5)
        }
        return false
    }

    private fun setScreen(on: Boolean) {
        shadowOf(power).setIsInteractive(on)
        app.sendBroadcast(Intent(if (on) Intent.ACTION_SCREEN_ON else Intent.ACTION_SCREEN_OFF))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun setPowerSave(on: Boolean) {
        shadowOf(power).setIsPowerSaveMode(on)
        app.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun controller_stopsOnScreenOffAndPowerSaveAndResumes() {
        controller.show(sampleInput(), isPlaying = true)
        assertTrue("no first frame", waitForFrames(1))

        setScreen(false)
        assertFalse(controller.isRunning)
        val frozen = controller.sceneSeconds()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5))
        assertEquals("scene time moved while the screen was off", frozen, controller.sceneSeconds(), 0f)

        setScreen(true)
        assertTrue(controller.isRunning)
        assertTrue("no frame after the screen came on", waitForFrames(shown.size + 1))

        setPowerSave(true)
        assertFalse(controller.isRunning)
        setPowerSave(false)
        assertTrue(controller.isRunning)

        controller.release()
        assertFalse(controller.isRunning)
        setScreen(true)
        assertFalse("released controller restarted", controller.isRunning)
    }

    @Test
    fun controller_runsOnlyForAPlayingAnimatedCard() {
        controller.show(sampleInput(), isPlaying = false)
        assertFalse(controller.isRunning)
        controller.show(sampleInput().copy(animationTheme = MediaCardAnimationTheme.NONE), isPlaying = true)
        assertFalse(controller.isRunning)
        controller.show(null, isPlaying = true)
        assertFalse(controller.isRunning)
        controller.release()
    }

    @Test
    fun controller_keepsSceneTimeAcrossParagraphsAndReusesTwoBitmaps() {
        controller.show(sampleInput(), isPlaying = true)
        assertTrue(waitForFrames(4))
        val before = controller.sceneSeconds()
        assertTrue(before > 0f)
        controller.show(sampleInput(current = "The next paragraph."), isPlaying = true)
        assertTrue(controller.sceneSeconds() >= before)
        assertTrue(waitForFrames(8))
        assertEquals(2, shown.toSet().size)
        controller.release()
    }

    @Test
    fun controller_lateFramesAreSkippedOnTheGrid() {
        assertEquals(1_250L, CardAnimationController.nextFrameDue(frameStart = 1_000L, now = 1_040L))
        assertEquals(1_500L, CardAnimationController.nextFrameDue(frameStart = 1_000L, now = 1_260L))
        assertEquals(2_000L, CardAnimationController.nextFrameDue(frameStart = 1_000L, now = 1_900L))
    }

    @Test
    fun invisibleMediaTitle_isNonBlankZeroWidthSpace() {
        assertTrue(ServicePlaybackStateCoordinator.INVISIBLE_MEDIA_TITLE.isNotEmpty())
        assertEquals("\u200B", ServicePlaybackStateCoordinator.INVISIBLE_MEDIA_TITLE)
    }
}
