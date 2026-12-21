package com.novelarrow.reader.playback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.novelarrow.reader.util.AppLogger
import java.io.ByteArrayOutputStream

internal data class AutoParagraphCardInput(
    val novelTitle: String,
    val chapterTitle: String,
    val previousParagraph: String,
    val currentParagraph: String,
    val nextParagraph: String,
    val progressFooter: String,
    val speedLabel: String
)

internal data class RenderedArtwork(
    val bitmap: Bitmap,
    val jpegBytes: ByteArray
)

internal object AutoParagraphArtworkRenderer {

    private const val TAG = "AutoParagraphArtworkRenderer"
    const val SIZE_PX = 512

    private const val BG_COLOR = "#0F172A"
    private const val CARD_FILL_COLOR = "#1E293B"
    private const val ACCENT_COLOR = "#38BDF8"
    private const val DIVIDER_COLOR = "#1E293B"
    private const val HEADER_COLOR = "#94A3B8"
    private const val MUTED_TEXT_COLOR = "#7C8CA3"
    private const val CURRENT_TEXT_COLOR = "#F8FAFC"

    private const val HORIZONTAL_PAD = 24f
    private const val TEXT_WIDTH = (SIZE_PX - 2 * 24)
    private const val CARD_TEXT_PAD = 18f
    private const val CARD_LEFT = 16f
    private const val CARD_TOP = 168f
    private const val CARD_RIGHT = 496f
    private const val CARD_BOTTOM = 354f
    private const val CARD_RADIUS = 18f
    private const val JPEG_QUALITY = 88

    @Volatile
    private var lastKey: AutoParagraphCardInput? = null

    @Volatile
    private var lastArtwork: RenderedArtwork? = null

    fun getCached(input: AutoParagraphCardInput): RenderedArtwork? {
        return if (lastKey == input) lastArtwork else null
    }

    internal fun clearCacheForTesting() {
        lastKey = null
        lastArtwork = null
    }

    fun render(input: AutoParagraphCardInput): RenderedArtwork {
        val cachedKey = lastKey
        val cachedVal = lastArtwork
        if (cachedKey == input && cachedVal != null) {
            return cachedVal
        }

        val rendered = try {
            renderCard(input)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed rendering 3-paragraph artwork card: ${e.message}", e)
            renderFallback()
        }

        lastKey = input
        lastArtwork = rendered
        return rendered
    }

    private fun renderCard(input: AutoParagraphCardInput): RenderedArtwork {
        val bitmap = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor(BG_COLOR))

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(DIVIDER_COLOR)
            strokeWidth = 1.5f
        }
        canvas.drawLine(HORIZONTAL_PAD, 48f, SIZE_PX - HORIZONTAL_PAD, 48f, dividerPaint)
        canvas.drawLine(HORIZONTAL_PAD, 470f, SIZE_PX - HORIZONTAL_PAD, 470f, dividerPaint)

        // Top header (y = 14..46)
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(HEADER_COLOR)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val headerText = input.chapterTitle.ifBlank { input.novelTitle }.normalizeWhitespace()
        val ellipsizedHeader = TextUtils.ellipsize(
            headerText,
            headerPaint,
            SIZE_PX - 2 * HORIZONTAL_PAD,
            TextUtils.TruncateAt.END
        )
        canvas.drawText(
            ellipsizedHeader,
            0,
            ellipsizedHeader.length,
            HORIZONTAL_PAD,
            35f,
            headerPaint
        )

        // Top muted zone (y = 54..158)
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(MUTED_TEXT_COLOR)
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val prevText = input.previousParagraph.normalizeWhitespace().ifBlank { "Start of chapter" }
        drawCenteredLayout(
            canvas = canvas,
            text = prevText,
            paint = mutedPaint,
            width = TEXT_WIDTH,
            maxLines = 4,
            left = HORIZONTAL_PAD,
            zoneTop = 54f,
            zoneBottom = 158f
        )

        // Center highlighted card
        val cardRect = RectF(CARD_LEFT, CARD_TOP, CARD_RIGHT, CARD_BOTTOM)
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(CARD_FILL_COLOR)
            style = Paint.Style.FILL
        }
        val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(ACCENT_COLOR)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, cardFillPaint)
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, cardStrokePaint)

        val currentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(CURRENT_TEXT_COLOR)
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val currentText = input.currentParagraph.normalizeWhitespace()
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
        val nextText = input.nextParagraph.normalizeWhitespace().ifBlank { "End of chapter" }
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
            color = Color.parseColor(HEADER_COLOR)
            textSize = 16f
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val footerRightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(ACCENT_COLOR)
            textSize = 17f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(input.progressFooter, HORIZONTAL_PAD, 493f, footerLeftPaint)
        canvas.drawText(input.speedLabel, SIZE_PX - HORIZONTAL_PAD, 493f, footerRightPaint)

        return RenderedArtwork(bitmap = bitmap, jpegBytes = compressJpeg(bitmap))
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

    private fun renderFallback(): RenderedArtwork {
        val bitmap = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.parseColor(BG_COLOR))
        return RenderedArtwork(bitmap = bitmap, jpegBytes = compressJpeg(bitmap))
    }

    private fun compressJpeg(bitmap: Bitmap): ByteArray {
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        return output.toByteArray()
    }

    private fun String.normalizeWhitespace(): String {
        return trim().replace(Regex("\\s+"), " ")
    }
}
