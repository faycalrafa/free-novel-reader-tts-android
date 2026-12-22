package com.novelarrow.reader.playback

import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Arrays

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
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
            val frameIndex = when (theme) {
                MediaCardAnimationTheme.RAIN_THUNDER -> 14
                MediaCardAnimationTheme.STARLIGHT -> 9
                else -> 3
            }
            val animated = AutoParagraphArtworkRenderer.renderAnimatedFrame(input, frameIndex)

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
    fun rainThunder_isThunderFrameFollowsPeriodicWindow() {
        assertTrue(AutoParagraphAnimationOverlay.isThunderFrame(14))
        assertTrue(AutoParagraphAnimationOverlay.isThunderFrame(15))
        assertFalse(AutoParagraphAnimationOverlay.isThunderFrame(0))
    }

    @Test
    fun invisibleMediaTitle_isNonBlankZeroWidthSpace() {
        assertTrue(ServicePlaybackStateCoordinator.INVISIBLE_MEDIA_TITLE.isNotEmpty())
        assertEquals("\u200B", ServicePlaybackStateCoordinator.INVISIBLE_MEDIA_TITLE)
    }
}
