package com.novelarrow.reader.playback

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

internal data class MediaCardPalette(
    val bgColor: Int,
    val cardFillColor: Int,
    val accentColor: Int,
    val dividerColor: Int,
    val headerColor: Int,
    val mutedTextColor: Int,
    val currentTextColor: Int
)

internal object AutoParagraphAnimationOverlay {

    private val rainPalette = MediaCardPalette(
        bgColor = Color.parseColor("#0F172A"),
        cardFillColor = Color.parseColor("#1E293B"),
        accentColor = Color.parseColor("#38BDF8"),
        dividerColor = Color.parseColor("#1E293B"),
        headerColor = Color.parseColor("#94A3B8"),
        mutedTextColor = Color.parseColor("#7C8CA3"),
        currentTextColor = Color.parseColor("#F8FAFC")
    )

    private val snowfallPalette = MediaCardPalette(
        bgColor = Color.parseColor("#0C1929"),
        cardFillColor = Color.parseColor("#162942"),
        accentColor = Color.parseColor("#BAE6FD"),
        dividerColor = Color.parseColor("#1E3A5F"),
        headerColor = Color.parseColor("#93C5FD"),
        mutedTextColor = Color.parseColor("#8AA6C4"),
        currentTextColor = Color.parseColor("#F8FAFC")
    )

    private val firefliesPalette = MediaCardPalette(
        bgColor = Color.parseColor("#0B1A16"),
        cardFillColor = Color.parseColor("#142B24"),
        accentColor = Color.parseColor("#A3E635"),
        dividerColor = Color.parseColor("#1D3B31"),
        headerColor = Color.parseColor("#86EFAC"),
        mutedTextColor = Color.parseColor("#7FA697"),
        currentTextColor = Color.parseColor("#F7FEE7")
    )

    private val starlightPalette = MediaCardPalette(
        bgColor = Color.parseColor("#0E0F24"),
        cardFillColor = Color.parseColor("#1A1D3D"),
        accentColor = Color.parseColor("#C4B5FD"),
        dividerColor = Color.parseColor("#272B54"),
        headerColor = Color.parseColor("#A5B4FC"),
        mutedTextColor = Color.parseColor("#8B8EB5"),
        currentTextColor = Color.parseColor("#F5F3FF")
    )

    private val embersPalette = MediaCardPalette(
        bgColor = Color.parseColor("#1A0F0D"),
        cardFillColor = Color.parseColor("#2D1915"),
        accentColor = Color.parseColor("#FB923C"),
        dividerColor = Color.parseColor("#3F221C"),
        headerColor = Color.parseColor("#FDBA74"),
        mutedTextColor = Color.parseColor("#A8897E"),
        currentTextColor = Color.parseColor("#FFF7ED")
    )

    private data class RainDrop(val x: Float, val y: Float, val speed: Float, val alpha: Int)
    private data class SnowFlake(val x: Float, val y: Float, val radius: Float, val speed: Float, val phase: Float, val alpha: Int)
    private data class Firefly(val x: Float, val y: Float, val radius: Float, val phase: Float)
    private data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float, val isWhite: Boolean)
    private data class Ember(val x: Float, val y: Float, val radius: Float, val speed: Float, val phase: Float, val isYellow: Boolean)

    private val rainDrops: Array<RainDrop> = run {
        val rng = Random(101)
        Array(36) {
            RainDrop(
                x = rng.nextFloat() * 512f,
                y = rng.nextFloat() * 512f,
                speed = 28f + rng.nextFloat() * 20f,
                alpha = 48 + rng.nextInt(28)
            )
        }
    }

    private val snowFlakes: Array<SnowFlake> = run {
        val rng = Random(202)
        Array(28) {
            SnowFlake(
                x = rng.nextFloat() * 512f,
                y = rng.nextFloat() * 512f,
                radius = 2.0f + rng.nextFloat() * 2.2f,
                speed = 10f + rng.nextFloat() * 10f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 55 + rng.nextInt(31)
            )
        }
    }

    private val fireflies: Array<Firefly> = run {
        val rng = Random(303)
        Array(18) { idx ->
            val x: Float
            val y: Float
            when (idx % 4) {
                0 -> { x = 18f + rng.nextFloat() * 476f; y = 14f + rng.nextFloat() * 136f }
                1 -> { x = 18f + rng.nextFloat() * 476f; y = 370f + rng.nextFloat() * 124f }
                2 -> { x = 6f + rng.nextFloat() * 18f; y = 158f + rng.nextFloat() * 200f }
                else -> { x = 488f + rng.nextFloat() * 18f; y = 158f + rng.nextFloat() * 200f }
            }
            Firefly(
                x = x,
                y = y,
                radius = 2.2f + rng.nextFloat() * 2.0f,
                phase = rng.nextFloat() * (2f * PI.toFloat())
            )
        }
    }

    private val stars: Array<Star> = run {
        val rng = Random(404)
        Array(26) { idx ->
            Star(
                x = 12f + rng.nextFloat() * 488f,
                y = 12f + rng.nextFloat() * 488f,
                radius = 1.2f + rng.nextFloat() * 1.4f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                isWhite = idx % 2 == 0
            )
        }
    }

    private val embers: Array<Ember> = run {
        val rng = Random(505)
        Array(22) { idx ->
            Ember(
                x = 16f + rng.nextFloat() * 480f,
                y = rng.nextFloat() * 512f,
                radius = 1.6f + rng.nextFloat() * 1.6f,
                speed = 14f + rng.nextFloat() * 14f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                isYellow = idx % 3 == 0
            )
        }
    }

    private val colorRainStreak = Color.parseColor("#CBD5E1")
    private val colorFlashPeak = Color.parseColor("#DBEAFE")
    private val colorFlashAfterglow = Color.parseColor("#BFDBFE")
    private val colorBolt = Color.parseColor("#E0F2FE")
    private val colorSnow = Color.parseColor("#E0F2FE")
    private val colorFireflyCore = Color.parseColor("#D9F99D")
    private val colorStarPurple = Color.parseColor("#E9D5FF")
    private val colorStarGlow = Color.parseColor("#6366F1")
    private val colorEmberOrange = Color.parseColor("#FB923C")
    private val colorEmberYellow = Color.parseColor("#FDE047")
    private val colorEmberGlow = Color.parseColor("#EA580C")

    fun paletteFor(theme: MediaCardAnimationTheme): MediaCardPalette = when (theme) {
        MediaCardAnimationTheme.RAIN_THUNDER, MediaCardAnimationTheme.NONE -> rainPalette
        MediaCardAnimationTheme.SNOWFALL -> snowfallPalette
        MediaCardAnimationTheme.FIREFLIES -> firefliesPalette
        MediaCardAnimationTheme.STARLIGHT -> starlightPalette
        MediaCardAnimationTheme.EMBERS -> embersPalette
    }

    fun isThunderFrame(frameIndex: Int): Boolean = frameIndex.mod(18) in 14..15

    fun drawBackgroundLayer(canvas: Canvas, sizePx: Int, theme: MediaCardAnimationTheme, frameIndex: Int) {
        val size = sizePx.toFloat()
        when (theme) {
            MediaCardAnimationTheme.RAIN_THUNDER -> drawThunderBackground(canvas, frameIndex)
            MediaCardAnimationTheme.STARLIGHT -> drawStarlightBackground(canvas, size, frameIndex)
            MediaCardAnimationTheme.EMBERS -> drawEmbersBackground(canvas, size, frameIndex)
            MediaCardAnimationTheme.SNOWFALL,
            MediaCardAnimationTheme.FIREFLIES,
            MediaCardAnimationTheme.NONE -> Unit
        }
    }

    fun drawForegroundLayer(canvas: Canvas, sizePx: Int, theme: MediaCardAnimationTheme, frameIndex: Int) {
        val size = sizePx.toFloat()
        when (theme) {
            MediaCardAnimationTheme.RAIN_THUNDER -> drawRainForeground(canvas, size, frameIndex)
            MediaCardAnimationTheme.SNOWFALL -> drawSnowForeground(canvas, size, frameIndex)
            MediaCardAnimationTheme.FIREFLIES -> drawFirefliesForeground(canvas, frameIndex)
            MediaCardAnimationTheme.STARLIGHT -> drawStarlightForeground(canvas, frameIndex)
            MediaCardAnimationTheme.EMBERS -> drawEmbersForeground(canvas, size, frameIndex)
            MediaCardAnimationTheme.NONE -> Unit
        }
    }

    private fun drawThunderBackground(canvas: Canvas, frameIndex: Int) {
        val cycle = frameIndex.mod(18)
        if (cycle == 14) {
            val flashPaint = Paint().apply {
                color = colorFlashPeak
                alpha = 46
            }
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), flashPaint)

            val boltPath = Path().apply {
                moveTo(466f, 10f)
                lineTo(444f, 48f)
                lineTo(458f, 54f)
                lineTo(432f, 106f)
                lineTo(448f, 112f)
                lineTo(418f, 165f)
            }
            val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorBolt
                alpha = 180
                style = Paint.Style.STROKE
                strokeWidth = 3f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(boltPath, boltPaint)
        } else if (cycle == 15) {
            val afterglowPaint = Paint().apply {
                color = colorFlashAfterglow
                alpha = 20
            }
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), afterglowPaint)
        }
    }

    private fun drawStarlightBackground(canvas: Canvas, size: Float, frameIndex: Int) {
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.85f,
                size * 0.14f,
                size * 0.55f,
                intArrayOf(
                    Color.argb(42, Color.red(colorStarGlow), Color.green(colorStarGlow), Color.blue(colorStarGlow)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size, size, glowPaint)

        if (frameIndex.mod(16) == 9) {
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                alpha = 120
                strokeWidth = 2f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(size - 20f, 14f, size - 122f, 115f, streakPaint)
        }
    }

    private fun drawEmbersBackground(canvas: Canvas, size: Float, frameIndex: Int) {
        val pulse = (sin(frameIndex * 0.45) * 0.5 + 0.5).toFloat()
        val glowAlpha = (28f + pulse * 14f).toInt()
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f,
                size * 1.02f,
                size * 0.65f,
                intArrayOf(
                    Color.argb(glowAlpha, Color.red(colorEmberGlow), Color.green(colorEmberGlow), Color.blue(colorEmberGlow)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size, size, glowPaint)
    }

    private fun drawRainForeground(canvas: Canvas, size: Float, frameIndex: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorRainStreak
            strokeWidth = 1.6f
            strokeCap = Paint.Cap.ROUND
        }
        for (drop in rainDrops) {
            val y = (drop.y + frameIndex * drop.speed).mod(size + 32f) - 16f
            val x = (drop.x - frameIndex * 6f).mod(size + 16f) - 8f
            paint.alpha = drop.alpha
            canvas.drawLine(x, y, x - 8f, y + 24f, paint)
        }
    }

    private fun drawSnowForeground(canvas: Canvas, size: Float, frameIndex: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorSnow
            style = Paint.Style.FILL
        }
        for (flake in snowFlakes) {
            val y = (flake.y + frameIndex * flake.speed).mod(size + 16f) - 8f
            val sway = sin(frameIndex * 0.35f + flake.phase) * 10f
            val x = (flake.x + sway).mod(size)
            paint.alpha = flake.alpha
            canvas.drawCircle(x, y, flake.radius, paint)
        }
    }

    private fun drawFirefliesForeground(canvas: Canvas, frameIndex: Int) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorFireflyCore
            style = Paint.Style.FILL
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorFireflyCore
            style = Paint.Style.FILL
        }
        for (fly in fireflies) {
            val pulse = (sin(frameIndex * 0.55f + fly.phase) * 0.5f + 0.5f)
            val dx = sin(frameIndex * 0.25f + fly.phase) * 5f
            val dy = sin(frameIndex * 0.32f + fly.phase * 1.3f) * 4f
            haloPaint.alpha = (16 + pulse * 8f).toInt().coerceAtMost(24)
            corePaint.alpha = (45 + pulse * 65f).toInt()
            canvas.drawCircle(fly.x + dx, fly.y + dy, fly.radius * 3.2f, haloPaint)
            canvas.drawCircle(fly.x + dx, fly.y + dy, fly.radius, corePaint)
        }
    }

    private fun drawStarlightForeground(canvas: Canvas, frameIndex: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        for (star in stars) {
            val twinkle = (sin(frameIndex * 0.6f + star.phase) * 0.5f + 0.5f)
            paint.color = if (star.isWhite) Color.WHITE else colorStarPurple
            paint.alpha = (40 + twinkle * 55f).toInt()
            canvas.drawCircle(star.x, star.y, star.radius, paint)
        }
    }

    private fun drawEmbersForeground(canvas: Canvas, size: Float, frameIndex: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        for (ember in embers) {
            val y = size - ((size - ember.y + frameIndex * ember.speed).mod(size + 16f) - 8f)
            val sway = sin(frameIndex * 0.4f + ember.phase) * 9f
            val x = (ember.x + sway).mod(size)
            val pulse = (sin(frameIndex * 0.7f + ember.phase) * 0.5f + 0.5f)
            paint.color = if (ember.isYellow) colorEmberYellow else colorEmberOrange
            paint.alpha = (50 + pulse * 40f).toInt()
            canvas.drawCircle(x, y, ember.radius, paint)
        }
    }
}
