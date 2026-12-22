package com.novelarrow.reader.ambient

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.StaticLayout
import android.text.TextPaint
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.playback.AutoParagraphArtworkRenderer
import com.novelarrow.reader.playback.AutoParagraphCardInput
import com.novelarrow.reader.playback.MediaCardPalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AmbientSceneTest {

    private val animated = MediaCardAnimationTheme.entries - MediaCardAnimationTheme.NONE
    private val cardStyle = AmbientStyle(density = 0.8f, intensity = 0.88f, motionScale = 0.35f, unit = 512f / 300f)

    private fun readerStyle(dark: Boolean, width: Int) = AmbientStyle(isDark = dark, unit = width / 393f)

    private fun page(dark: Boolean) = if (dark) 0xFF111113.toInt() else 0xFFFAFAFA.toInt()

    private fun frame(scene: AmbientScene, w: Int, h: Int, t: Float, style: AmbientStyle, page: Int = page(style.isDark)): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(page)
        scene.drawBackground(canvas, w.toFloat(), h.toFloat(), t, style)
        scene.drawForeground(canvas, w.toFloat(), h.toFloat(), t, style)
        return bitmap
    }

    private fun pixels(bitmap: Bitmap) =
        IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }

    @Test
    fun everySceneDrawsAtCardReaderAndEmptySizes() {
        for (theme in animated) {
            val scene = AmbientScenes.of(theme)
            for (dark in listOf(true, false)) {
                val card = frame(scene, 512, 512, 6f, cardStyle.copy(isDark = dark))
                val reader = frame(scene, 1080, 2340, 6f, readerStyle(dark, 1080))
                assertTrue("$theme card is blank", pixels(card).distinct().size > 50)
                assertTrue("$theme reader is blank", pixels(reader).distinct().size > 50)
            }
            val untouched = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            scene.drawBackground(Canvas(untouched), 0f, 0f, 6f, cardStyle)
            scene.drawForeground(Canvas(untouched), 0f, 0f, 6f, cardStyle)
            assertTrue("$theme drew at size 0", pixels(untouched).all { it == 0 })
        }
    }

    @Test
    fun sceneIsAPureFunctionOfTime() {
        for (theme in animated) {
            val scene = AmbientScenes.of(theme)
            val first = frame(scene, 512, 512, 17.25f, cardStyle)
            val later = frame(scene, 512, 512, 17.5f, cardStyle)
            // Draw elsewhere in time and size first, so leftovers from another frame would show.
            frame(scene, 270, 585, 91f, readerStyle(false, 270))
            assertTrue("$theme differs at the same time", first.sameAs(frame(scene, 512, 512, 17.25f, cardStyle)))
            assertTrue("$theme differs between instances", first.sameAs(frame(AmbientScenes.of(theme), 512, 512, 17.25f, cardStyle)))
            assertFalse("$theme does not move", first.sameAs(later))
        }
    }

    @Test
    fun noneDrawsNothing() {
        val blank = frame(AmbientScenes.of(MediaCardAnimationTheme.NONE), 64, 64, 3f, cardStyle)
        assertTrue(pixels(blank).all { it == page(true) })
    }

    /** One display frame at 90 Hz changes little, also after hours: nothing pops in, out or across. */
    @Test
    fun motionIsContinuous() {
        val style = readerStyle(true, 270)
        for (theme in animated) {
            val scene = AmbientScenes.of(theme)
            for (start in listOf(0.5f, 7_201f)) {
                for (step in 0 until 40) {
                    val t = start + step * 0.31f
                    if (theme == MediaCardAnimationTheme.RAIN_THUNDER && nearStrike(t)) continue
                    val a = pixels(frame(scene, 270, 585, t, style))
                    val b = pixels(frame(scene, 270, 585, t + 1f / 90f, style))
                    val change = a.indices.sumOf { abs(Color.green(a[it]) - Color.green(b[it])).toLong() } / a.size.toDouble()
                    assertTrue("$theme jumps by $change at $t", change < 1.0)
                }
            }
        }
    }

    private val strikes = EventClock(10f, 1.5f, 105)

    private fun nearStrike(t: Float): Boolean {
        val latest = strikes.latest(t.toDouble() + 0.1)
        return latest >= 0 && t - strikes.startOf(latest) < 2.0
    }

    @Test
    fun rareEventsKeepTheirGaps() {
        val shootingStars = EventClock(8.5f, 1.25f, 404)
        for (i in 0 until 500) {
            assertTrue(strikes.startOf(i + 1) - strikes.startOf(i) in 7.0..13.0)
            assertTrue(shootingStars.startOf(i + 1) - shootingStars.startOf(i) in 6.0..11.0)
            assertEquals(i, strikes.latest(strikes.startOf(i) + 0.01))
        }
        assertEquals(-1, strikes.latest(0.0))
    }

    @Test
    fun readerTextKeepsContrast() {
        val times = (0 until 10).map { 1f + it * 3.7f } + (strikes.startOf(0) + 0.1).toFloat() + (strikes.startOf(1) + 0.45).toFloat()
        for (theme in animated) {
            val scene = AmbientScenes.of(theme)
            for (dark in listOf(true, false)) {
                val text = if (dark) 0xFFE4E4E7.toInt() else 0xFF18181B.toInt()
                for (t in times) {
                    val low = lowContrastShare(pixels(frame(scene, 540, 1170, t, readerStyle(dark, 540))), text)
                    assertTrue("$theme dark=$dark: $low of the page is too close to the text at $t", low < 0.01)
                }
            }
        }
    }

    @Test
    fun cardTextKeepsContrastOutsideLightning() {
        for (theme in animated) {
            val scene = AmbientScenes.of(theme)
            val palette = MediaCardPalettes.paletteFor(theme)
            for (step in 0 until 12) {
                val t = 1f + step * 3.7f
                if (theme == MediaCardAnimationTheme.RAIN_THUNDER && nearStrike(t)) continue
                val all = pixels(frame(scene, 512, 512, t, cardStyle, palette.bgColor))
                val low = lowContrastShare(all, palette.mutedTextColor)
                assertTrue("$theme: $low of the card is too close to the text at $t", low < 0.03)
            }
        }
    }

    private fun lowContrastShare(pixels: IntArray, text: Int): Double {
        val textLight = Color.luminance(text) + 0.05
        val low = pixels.count {
            val light = Color.luminance(it) + 0.05
            maxOf(light, textLight) / minOf(light, textLight) < 4.5
        }
        return low.toDouble() / pixels.size
    }

    /** One picture per theme for a human eye: card, dark reader and light reader. */
    @Test
    fun writePreviews() {
        val dir = File("build/ambient-preview").apply { mkdirs() }
        for (theme in animated) {
            val t = if (theme == MediaCardAnimationTheme.RAIN_THUNDER) (strikes.startOf(1) + 0.45).toFloat() else 9.3f
            val sheet = Bitmap.createBitmap(512 + 2 * 540, 1170, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            val input = AutoParagraphCardInput(
                novelTitle = "The Glass Citadel",
                chapterTitle = "Chapter 12",
                previousParagraph = "The night wind swept across the silent courtyard as lanterns flickered.",
                currentParagraph = "Aria stepped forward and opened the sealed letter bearing the royal crest.",
                nextParagraph = "Inside, a single sentence warned her not to trust the council at dawn.",
                progressFooter = "¶ 4/28",
                speedLabel = "1.0x",
                animationTheme = theme
            )
            canvas.drawBitmap(AutoParagraphArtworkRenderer.renderAnimatedFrame(input, t).bitmap, 0f, 0f, null)
            val scene = AmbientScenes.of(theme)
            for ((column, dark) in listOf(true, false).withIndex()) {
                val reader = frame(scene, 1080, 2340, t, readerStyle(dark, 1080))
                drawReaderText(Canvas(reader), if (dark) 0xFFE4E4E7.toInt() else 0xFF18181B.toInt())
                val left = 512f + column * 540f
                canvas.drawBitmap(reader, null, RectF(left, 0f, left + 540f, 1170f), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val file = File(dir, "${theme.name.lowercase()}.png")
            file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(file.length() > 0)
        }
        assertEquals(5, dir.listFiles { f -> f.extension == "png" }?.size)
    }

    private fun drawReaderText(canvas: Canvas, color: Int) {
        val text = "The night wind swept across the silent courtyard as lanterns flickered. Aria stepped forward " +
            "and opened the sealed letter bearing the royal crest, and for a moment nobody dared to breathe."
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = 46f
        }
        val paragraph = StaticLayout.Builder.obtain(text, 0, text.length, paint, 960).setLineSpacing(0f, 1.5f).build()
        canvas.translate(60f, 200f)
        repeat(3) {
            paragraph.draw(canvas)
            canvas.translate(0f, paragraph.height + 60f)
        }
    }
}
