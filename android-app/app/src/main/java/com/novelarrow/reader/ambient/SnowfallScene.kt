package com.novelarrow.reader.ambient

import android.graphics.Canvas
import kotlin.math.sqrt

/** Snow at three depths over faint snowbound hills; slow gusts carry every layer at its own rate. */
internal class SnowfallScene : AmbientScene {
    private val brush = SpriteBrush()

    init {
        GlowSprites.dot
        GlowSprites.blur
        GlowSprites.snowCrystal
        GlowSprites.disc
        GlowSprites.pine
        GlowSprites.fade
        GlowSprites.clouds
    }

    override fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val time = t.toDouble() * style.motionScale
        val dark = style.isDark
        val k = style.intensity
        brush.rect(canvas, GlowSprites.fade, 0f, 0f, w, h * 0.9f, if (dark) 0x2F4159 else 0xA9C0DC, k * if (dark) 0.46f else 0.42f)
        val reach = maxOf(w * 0.8f, 200f * style.unit)
        for (i in 0 until 3) {
            val x = w * (0.2f + 0.3f * i) + wander(time, 60.0 + i * 11, i * 0.3f) * w * 0.3f
            brush.at(canvas, GlowSprites.clouds[i], x, h * (0.06f + 0.09f * i), reach, reach * 0.5f, if (dark) 0x7E97B8 else 0xFFFFFF, k * if (dark) 0.15f else 0.55f)
        }
        drawFar(canvas, w, h, time, style)
        drawHills(canvas, w, h, style)
        drawMid(canvas, w, h, time, style)
    }

    override fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val time = t.toDouble() * style.motionScale
        val u = style.unit
        val color = if (style.isDark) 0xDCE8F6 else 0x8FAACB
        for (i in 0 until visibleCount(near, 12, w, h, style)) {
            val r = mix(9f, 21f, near[i, 0]) * u
            val y = fallY(near, i, time, h, r, 50f * u)
            val x = driftX(near, i, time, w, r, 1.5f * u, 20f * u)
            brush.round(canvas, GlowSprites.blur, x, y, r, color, mix(0.14f, 0.27f, near[i, 1]) * style.intensity)
        }
    }

    private fun drawFar(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val u = style.unit
        val color = if (style.isDark) 0xB9CAE0 else 0x8FA8C8
        for (i in 0 until visibleCount(far, 125, w, h, style)) {
            val r = mix(0.9f, 1.7f, far[i, 0]) * u
            val y = fallY(far, i, time, h, r, 17f * u)
            val x = driftX(far, i, time, w, r, 0.45f * u, 5f * u)
            brush.round(canvas, GlowSprites.dot, x, y, r, color, mix(0.25f, 0.6f, far[i, 1]) * style.intensity)
        }
    }

    private fun drawMid(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val u = style.unit
        val color = if (style.isDark) 0xDDE8F5 else 0x7894B8
        for (i in 0 until visibleCount(mid, 54, w, h, style)) {
            val crystal = i % 4 == 0
            val r = (if (crystal) mix(5f, 8f, mid[i, 0]) else mix(2f, 3.6f, mid[i, 0])) * u
            val y = fallY(mid, i, time, h, r, 31f * u)
            val x = driftX(mid, i, time, w, r, 0.9f * u, 12f * u)
            val alpha = mix(0.35f, 0.75f, mid[i, 1]) * style.intensity
            if (crystal) {
                val turn = mid[i, 4] * 360f + wander(time, 19.0, mid[i, 3]) * 120f
                brush.turned(canvas, GlowSprites.snowCrystal, x, y, r, r, turn, color, alpha * 0.8f)
            } else if (style.isDark) {
                brush.round(canvas, GlowSprites.dot, x, y, r, color, alpha)
            } else {
                // Hard blue dots look like specks on a pale page; soft puffs still read as snow.
                brush.round(canvas, GlowSprites.blur, x, y, r * 1.8f, color, alpha * 0.75f)
            }
        }
    }

    private fun drawHills(canvas: Canvas, w: Float, h: Float, style: AmbientStyle) {
        val u = style.unit
        val dark = style.isDark
        val k = style.intensity
        val rise = minOf(h * 0.13f, 92f * u)
        val back = if (dark) 0x26323F else 0xD3DFEC
        val front = if (dark) 0x34424F else 0xE6EEF6
        val trees = if (dark) 0x1D2833 else 0xC3D2E2
        val ry = rise * 2.4f
        val backTop = h - rise * 0.75f
        val frontTop = h - rise * 0.62f
        val treeCount = (w / (30f * u)).toInt().coerceIn(4, 30)
        for (i in 0 until treeCount) {
            val x = w * (i + hash01(i, 61)) / treeCount
            val tall = mix(24f, 50f, hash01(i, 62)) * u
            val ground = minOf(hillY(x, w * 0.82f, w * 1.05f, backTop, ry), hillY(x, w * 0.16f, w * 0.95f, frontTop, ry))
            brush.rect(canvas, GlowSprites.pine, x - tall * 0.27f, ground - tall, x + tall * 0.27f, ground + 6f * u, trees, k * 0.9f)
        }
        brush.at(canvas, GlowSprites.disc, w * 0.82f, backTop + ry, w * 1.05f, ry, back, k)
        brush.at(canvas, GlowSprites.disc, w * 0.16f, frontTop + ry, w * 0.95f, ry, front, k)
    }

    private fun hillY(x: Float, centre: Float, rx: Float, top: Float, ry: Float): Float {
        val across = ((x - centre) / rx).coerceIn(-1f, 1f)
        return top + ry * (1f - sqrt(1f - across * across))
    }

    private fun fallY(seeds: Seeds, i: Int, time: Double, h: Float, r: Float, speed: Float): Float {
        val travel = h + r * 4f
        val eased = time * speed * mix(0.75f, 1.25f, seeds[i, 2]) + wave(time, 6.0 + seeds[i, 3] * 5.0, seeds[i, 4]) * speed * 0.35f
        return wrap(eased + seeds[i, 5] * travel, travel.toDouble()) - r * 2f
    }

    private fun driftX(seeds: Seeds, i: Int, time: Double, w: Float, r: Float, wind: Float, sway: Float): Float {
        val span = w + r * 4f + sway * 2f
        val gust = time * 7.0 + wander(time, 27.0, 0.15f) * 46f
        val x = seeds[i, 6] * span + gust * wind + wander(time, 7.0 + seeds[i, 4] * 5.0, seeds[i, 3]) * sway
        return wrap(x, span.toDouble()) - r * 2f - sway
    }

    private companion object {
        val far = Seeds(188, 7, 201)
        val mid = Seeds(81, 7, 202)
        val near = Seeds(18, 7, 203)
    }
}
