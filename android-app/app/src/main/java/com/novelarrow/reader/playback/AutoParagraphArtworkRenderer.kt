package com.novelarrow.reader.playback

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.novelarrow.reader.R
import com.novelarrow.reader.ambient.AmbientScene
import com.novelarrow.reader.ambient.AmbientScenes
import com.novelarrow.reader.ambient.AmbientStyle
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import com.novelarrow.reader.util.mostlyArabic
import java.io.ByteArrayOutputStream

internal data class AutoParagraphCardInput(
    val novelTitle: String,
    val chapterTitle: String,
    val previousParagraph: String,
    val currentParagraph: String,
    val nextParagraph: String,
    val progressFooter: String,
    val speedLabel: String,
    val animationTheme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER
)

internal data class RenderedArtwork(
    val bitmap: Bitmap,
    val jpegBytes: ByteArray
)

internal object AutoParagraphArtworkRenderer {

    private const val TAG = "AutoParagraphArtworkRenderer"
    const val SIZE_PX = 512

    private const val HORIZONTAL_PAD = 24f
    private const val TEXT_WIDTH = (SIZE_PX - 2 * 24)
    private const val CARD_TEXT_PAD = 18f
    private const val CARD_LEFT = 16f
    private const val CARD_TOP = 168f
    private const val CARD_RIGHT = 496f
    private const val CARD_BOTTOM = 354f
    private const val CARD_RADIUS = 18f
    private const val TEXT_SHADOW_PX = 7f
    private const val JPEG_QUALITY_STATIC = 88
    private const val JPEG_QUALITY_ANIMATED = 80

    private val SCENE_STYLE = AmbientStyle(
        isDark = true,
        density = 0.8f,
        intensity = 0.88f,
        motionScale = 0.35f,
        unit = SIZE_PX / 300f
    )

    private val sceneLock = Any()
    private var lastScene: AmbientScene? = null
    private var lastSceneTheme: MediaCardAnimationTheme? = null

    @Volatile
    private var lastKey: AutoParagraphCardInput? = null

    @Volatile
    private var lastArtwork: RenderedArtwork? = null

    @Volatile
    private var lastTextLayerKey: AutoParagraphCardInput? = null

    @Volatile
    private var lastTextLayer: Bitmap? = null

    @Volatile
    private var arabicRegular: Typeface? = null

    @Volatile
    private var arabicBold: Typeface? = null

    /** Loads the fonts for Arabic text; the renderer has no context of its own. */
    fun loadFonts(context: Context) {
        try {
            arabicRegular = context.resources.getFont(R.font.noto_kufi_arabic_regular)
            arabicBold = context.resources.getFont(R.font.noto_kufi_arabic_bold)
        } catch (e: Resources.NotFoundException) {
            AppLogger.w(TAG, "Arabic font missing, using the system font", e)
        }
    }

    internal fun typefaceFor(text: String, bold: Boolean): Typeface {
        val arabic = if (bold) arabicBold else arabicRegular
        return arabic?.takeIf { mostlyArabic(text) }
            ?: Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun getCached(input: AutoParagraphCardInput): RenderedArtwork? {
        return if (lastKey == input) lastArtwork else null
    }

    internal fun clearCacheForTesting() {
        lastKey = null
        lastArtwork = null
        lastTextLayerKey = null
        lastTextLayer = null
    }

    fun render(input: AutoParagraphCardInput): RenderedArtwork {
        val cachedKey = lastKey
        val cachedVal = lastArtwork
        if (cachedKey == input && cachedVal != null) {
            return cachedVal
        }

        val rendered = try {
            val palette = MediaCardPalettes.paletteFor(input.animationTheme)
            val textLayer = getOrBuildTextLayer(input)
            val bitmap = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(palette.bgColor)
            canvas.drawBitmap(textLayer, 0f, 0f, null)
            RenderedArtwork(bitmap = bitmap, jpegBytes = compressJpeg(bitmap, JPEG_QUALITY_STATIC))
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed rendering 3-paragraph artwork card: ${e.message}", e)
            renderFallback(input.animationTheme)
        }

        lastKey = input
        lastArtwork = rendered
        return rendered
    }

    /**
     * Draws the card with its scene at [timeSec]. [reuse] is a mutable card-sized bitmap that nothing
     * shows any more; without it a new bitmap is allocated.
     */
    fun renderAnimatedFrame(
        input: AutoParagraphCardInput,
        timeSec: Float,
        reuse: Bitmap? = null
    ): RenderedArtwork = synchronized(sceneLock) {
        try {
            val scene = sceneFor(input.animationTheme)
            val size = SIZE_PX.toFloat()
            val bitmap = reuse ?: Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(MediaCardPalettes.paletteFor(input.animationTheme).bgColor)
            scene.drawBackground(canvas, size, size, timeSec, SCENE_STYLE)
            canvas.drawBitmap(getOrBuildTextLayer(input), 0f, 0f, null)
            scene.drawForeground(canvas, size, size, timeSec, SCENE_STYLE)
            RenderedArtwork(bitmap = bitmap, jpegBytes = compressJpeg(bitmap, JPEG_QUALITY_ANIMATED))
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed rendering animated artwork frame: ${e.message}", e)
            renderFallback(input.animationTheme)
        }
    }

    private fun sceneFor(theme: MediaCardAnimationTheme): AmbientScene {
        lastScene?.let { if (lastSceneTheme == theme) return it }
        return AmbientScenes.of(theme).also {
            lastScene = it
            lastSceneTheme = theme
        }
    }

    private fun getOrBuildTextLayer(input: AutoParagraphCardInput): Bitmap {
        val cachedKey = lastTextLayerKey
        val cachedLayer = lastTextLayer
        if (cachedKey == input && cachedLayer != null) {
            return cachedLayer
        }
        val layer = buildTextLayer(input)
        lastTextLayerKey = input
        lastTextLayer = layer
        return layer
    }

    private fun buildTextLayer(input: AutoParagraphCardInput): Bitmap {
        val palette = MediaCardPalettes.paletteFor(input.animationTheme)
        val bitmap = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.dividerColor
            strokeWidth = 1.5f
        }
        canvas.drawLine(HORIZONTAL_PAD, 470f, SIZE_PX - HORIZONTAL_PAD, 470f, dividerPaint)

        // Top muted zone shifted up so Android Auto app icon badge never overlaps text (y = 26..154)
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedTextColor
            textSize = 17f
            setShadowLayer(TEXT_SHADOW_PX, 0f, 0f, palette.bgColor)
        }
        val prevText = input.previousParagraph.normalizeWhitespace().ifBlank { AppText.get(R.string.playback_chapter_start) }
        mutedPaint.typeface = typefaceFor(prevText, bold = false)
        drawCenteredLayout(
            canvas = canvas,
            text = prevText,
            paint = mutedPaint,
            width = TEXT_WIDTH,
            maxLines = 4,
            left = HORIZONTAL_PAD,
            zoneTop = 26f,
            zoneBottom = 154f
        )

        // Center highlighted card
        val cardRect = RectF(CARD_LEFT, CARD_TOP, CARD_RIGHT, CARD_BOTTOM)
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardFillColor
            style = Paint.Style.FILL
        }
        val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentColor
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, cardFillPaint)
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, cardStrokePaint)

        val currentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.currentTextColor
            textSize = 21f
        }
        val currentText = input.currentParagraph.normalizeWhitespace()
        currentPaint.typeface = typefaceFor(currentText, bold = true)
        val cardTextWidth = (CARD_RIGHT - CARD_LEFT - 2 * CARD_TEXT_PAD).toInt()
        drawCenteredLayout(
            canvas = canvas,
            text = currentText,
            paint = currentPaint,
            width = cardTextWidth,
            maxLines = 6,
            left = CARD_LEFT + CARD_TEXT_PAD,
            zoneTop = CARD_TOP + 10f,
            zoneBottom = CARD_BOTTOM - 10f
        )

        // Bottom muted zone (y = 364..464)
        val nextText = input.nextParagraph.normalizeWhitespace().ifBlank { AppText.get(R.string.playback_chapter_end) }
        mutedPaint.typeface = typefaceFor(nextText, bold = false)
        drawCenteredLayout(
            canvas = canvas,
            text = nextText,
            paint = mutedPaint,
            width = TEXT_WIDTH,
            maxLines = 4,
            left = HORIZONTAL_PAD,
            zoneTop = 364f,
            zoneBottom = 464f
        )

        // Footer (y = 472..502)
        val footerLeftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.headerColor
            textSize = 16f
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            setShadowLayer(TEXT_SHADOW_PX, 0f, 0f, palette.bgColor)
        }
        val footerRightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentColor
            textSize = 17f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(TEXT_SHADOW_PX, 0f, 0f, palette.bgColor)
        }
        canvas.drawText(input.progressFooter, HORIZONTAL_PAD, 493f, footerLeftPaint)
        canvas.drawText(input.speedLabel, SIZE_PX - HORIZONTAL_PAD, 493f, footerRightPaint)

        return bitmap
    }

    private fun drawCenteredLayout(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        width: Int,
        maxLines: Int,
        left: Float,
        zoneTop: Float,
        zoneBottom: Float
    ) {
        if (text.isEmpty() || width <= 0) return
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(2f, 1.08f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        val zoneHeight = zoneBottom - zoneTop
        val drawTop = zoneTop + ((zoneHeight - layout.height) / 2f).coerceAtLeast(0f)

        canvas.save()
        canvas.clipRect(left, zoneTop, left + width, zoneBottom)
        canvas.translate(left, drawTop)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun renderFallback(theme: MediaCardAnimationTheme = MediaCardAnimationTheme.RAIN_THUNDER): RenderedArtwork {
        val bitmap = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(MediaCardPalettes.paletteFor(theme).bgColor)
        return RenderedArtwork(bitmap = bitmap, jpegBytes = compressJpeg(bitmap, JPEG_QUALITY_STATIC))
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
        return output.toByteArray()
    }

    private fun String.normalizeWhitespace(): String {
        return trim().replace(Regex("\\s+"), " ")
    }
}
