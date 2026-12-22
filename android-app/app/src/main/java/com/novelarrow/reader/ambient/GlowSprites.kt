package com.novelarrow.reader.ambient

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Alpha-only sprites shared by all scenes, built once on first use. Paint colour tints them, so a
 * glow costs one textured quad per frame instead of a gradient or a blur.
 */
internal object GlowSprites {
    /** Wide gaussian falloff for halos and large light areas. */
    val glow: Bitmap by lazy { sprite(256, 256, grain = 3.5f) { x, y -> gaussian(hypot(x, y), 0.36f) } }

    /** Small bright centre with a soft edge: sparks, stars and flakes. */
    val dot: Bitmap by lazy { sprite(32, 32) { x, y -> 1f - smooth(0.35f, 0.95f, hypot(x, y)) } }

    /** Out-of-focus disc: even inside, slightly brighter near a soft rim. */
    val bokeh: Bitmap by lazy {
        sprite(96, 96) { x, y ->
            val r = hypot(x, y)
            (0.72f + 0.28f * smooth(0.2f, 0.75f, r)) * (1f - smooth(0.62f, 0.98f, r))
        }
    }

    /** Heavily blurred particle without any visible rim. */
    val blur: Bitmap by lazy { sprite(64, 64) { x, y -> 1f - smooth(0.05f, 0.98f, hypot(x, y)) } }

    /** Large disc with a crisp edge, stretched into hills. */
    val disc: Bitmap by lazy { sprite(256, 256) { x, y -> 1f - smooth(0.955f, 0.995f, hypot(x, y)) } }

    /** Vertical streak: transparent tail at the top, bright head at the bottom. */
    val streak: Bitmap by lazy {
        sprite(16, 128) { x, y ->
            val along = (y + 1f) / 2f
            val head = 1f - smooth(0.93f, 1f, along)
            along * along * head * gaussian(abs(x), 0.42f)
        }
    }

    /** Vertical fade: opaque at the top, clear at the bottom. */
    val fade: Bitmap by lazy { sprite(64, 256, grain = 3f) { _, y -> 1f - smooth(-1f, 1f, y) } }

    /** Irregular soft clouds for mist, nebulae and smoke. */
    val clouds: Array<Bitmap> by lazy { Array(3) { cloud(11 + it * 17) } }

    val snowCrystal: Bitmap by lazy { drawn(96, 96, ::paintCrystal) }

    val pine: Bitmap by lazy { drawn(96, 176, ::paintPine) }

    /** Grass clumps rooted on the bottom edge. */
    val grass: Array<Bitmap> by lazy { Array(3) { i -> drawn(256, 192) { c, p -> paintGrass(c, p, 40 + i) } } }

    private fun gaussian(r: Float, sigma: Float): Float {
        val edge = exp(-0.5f / (sigma * sigma))
        return ((exp(-0.5f * r * r / (sigma * sigma)) - edge) / (1f - edge)).coerceIn(0f, 1f)
    }

    /**
     * [alphaAt] receives coordinates in -1..1. [grain] adds noise of that many alpha levels; it hides
     * the colour steps that a faint gradient shows when stretched over a whole page.
     */
    private inline fun sprite(width: Int, height: Int, grain: Float = 0f, alphaAt: (Float, Float) -> Float): Bitmap {
        val pixels = ByteArray(width * height)
        for (y in 0 until height) {
            val ny = if (height > 1) y * 2f / (height - 1) - 1f else 0f
            for (x in 0 until width) {
                val nx = x * 2f / (width - 1) - 1f
                val alpha = alphaAt(nx, ny).coerceIn(0f, 1f)
                val noise = if (grain > 0f) (hash01(x * 7919 + y, 977) * 2f - 1f) * grain * (alpha * 8f).coerceAtMost(1f) else 0f
                pixels[y * width + x] = (alpha * 255f + noise + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(pixels))
        bitmap.setHasMipMap(true)
        return bitmap
    }

    private inline fun drawn(width: Int, height: Int, paintOn: (Canvas, Paint) -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        paintOn(Canvas(bitmap), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        bitmap.setHasMipMap(true)
        return bitmap
    }

    private fun cloud(seed: Int): Bitmap = sprite(192, 192, grain = 2f) { x, y ->
        val warp = fractal(x * 1.6f + 9f, y * 1.6f, seed + 5) - 0.5f
        val body = smooth(0.26f, 0.80f, fractal(x * 1.9f + warp * 1.8f, y * 1.9f + warp, seed))
        body * (1f - smooth(0.25f, 0.98f, hypot(x, y)))
    }

    private fun fractal(x: Float, y: Float, seed: Int): Float =
        noise2(x, y, seed) * 0.52f + noise2(x * 2.1f, y * 2.1f, seed + 1) * 0.27f +
            noise2(x * 4.3f, y * 4.3f, seed + 2) * 0.14f + noise2(x * 8.7f, y * 8.7f, seed + 3) * 0.07f

    private fun noise2(x: Float, y: Float, seed: Int): Float {
        val row = kotlin.math.floor(y).toInt()
        val f = y - row
        val top = noise1(x.toDouble(), seed + row * 131)
        val bottom = noise1(x.toDouble(), seed + (row + 1) * 131)
        return mix(top, bottom, f * f * (3f - 2f * f))
    }

    private fun paintCrystal(canvas: Canvas, paint: Paint) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.strokeCap = Paint.Cap.ROUND
        repeat(6) {
            canvas.save()
            canvas.rotate(it * 60f, 48f, 48f)
            canvas.drawLine(48f, 48f, 48f, 7f, paint)
            canvas.drawLine(48f, 24f, 39f, 14f, paint)
            canvas.drawLine(48f, 24f, 57f, 14f, paint)
            canvas.drawLine(48f, 35f, 41f, 28f, paint)
            canvas.drawLine(48f, 35f, 55f, 28f, paint)
            canvas.restore()
        }
    }

    private fun paintPine(canvas: Canvas, paint: Paint) {
        val path = Path()
        for (tier in 0 until 6) {
            val top = 4f + tier * 24f
            val half = 13f + tier * 6.4f
            val base = top + 40f + tier * 1.5f
            path.moveTo(48f, top)
            path.quadTo(48f + half * 0.35f, base - 14f, 48f + half, base)
            path.quadTo(48f, base - 9f, 48f - half, base)
            path.quadTo(48f - half * 0.35f, base - 14f, 48f, top)
        }
        path.addRect(44f, 150f, 52f, 176f, Path.Direction.CW)
        canvas.drawPath(path, paint)
    }

    private fun paintGrass(canvas: Canvas, paint: Paint, seed: Int) {
        val path = Path()
        for (i in 0 until 17) {
            val root = 22f + i * 212f / 16f + (hash01(i, seed) - 0.5f) * 14f
            val centred = 1f - abs(root - 128f) / 128f
            val height = 60f + 118f * hash01(i, seed + 7) * (0.35f + 0.65f * centred)
            val lean = (hash01(i, seed + 13) - 0.5f) * 74f
            val half = 2.6f + hash01(i, seed + 19) * 2.4f
            val tipX = (root + lean).coerceIn(4f, 252f)
            path.moveTo(root - half, 194f)
            path.quadTo(root - half * 0.7f, 192f - height * 0.6f, tipX, 192f - height)
            path.quadTo(root + half * 1.3f, 192f - height * 0.55f, root + half, 194f)
            path.close()
        }
        canvas.drawPath(path, paint)
    }

    /** Four thin rays, for the brightest stars. */
    val sparkle: Bitmap by lazy {
        sprite(96, 96) { x, y ->
            val ray = { a: Float, b: Float -> exp(-abs(a) * 26f) * (1f - smooth(0f, 1f, abs(b))) }
            (ray(x, y) + ray(y, x)) * 0.9f
        }
    }
}

/** Draws tinted sprites with one reused paint and rectangle. */
internal class SpriteBrush {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val target = RectF()

    /** [rgb] without alpha; nothing is drawn when [alpha] is too low to be seen. */
    fun rect(canvas: Canvas, sprite: Bitmap, l: Float, t: Float, r: Float, b: Float, rgb: Int, alpha: Float) {
        val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
        if (a == 0) return
        paint.color = (a shl 24) or (rgb and 0xFFFFFF)
        target.set(l, t, r, b)
        canvas.drawBitmap(sprite, null, target, paint)
    }

    fun at(canvas: Canvas, sprite: Bitmap, x: Float, y: Float, rx: Float, ry: Float, rgb: Int, alpha: Float) =
        rect(canvas, sprite, x - rx, y - ry, x + rx, y + ry, rgb, alpha)

    fun round(canvas: Canvas, sprite: Bitmap, x: Float, y: Float, r: Float, rgb: Int, alpha: Float) =
        rect(canvas, sprite, x - r, y - r, x + r, y + r, rgb, alpha)

    fun turned(
        canvas: Canvas, sprite: Bitmap, x: Float, y: Float, rx: Float, ry: Float,
        degrees: Float, rgb: Int, alpha: Float
    ) {
        if (alpha * 255f < 0.5f) return
        canvas.save()
        canvas.rotate(degrees, x, y)
        at(canvas, sprite, x, y, rx, ry, rgb, alpha)
        canvas.restore()
    }
}
