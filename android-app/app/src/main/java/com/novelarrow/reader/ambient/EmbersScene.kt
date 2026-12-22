package com.novelarrow.reader.ambient

import android.graphics.Canvas
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot

/** Sparks rising on hot air from a flickering fire below the page, cooling as they climb. */
internal class EmbersScene : AmbientScene {
    private val brush = SpriteBrush()

    init {
        GlowSprites.dot
        GlowSprites.glow
        GlowSprites.blur
        GlowSprites.clouds
    }

    override fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val time = t.toDouble() * style.motionScale
        drawSmoke(canvas, w, h, time, style)
        drawFire(canvas, w, h, t.toDouble() * mix(1f, style.motionScale, 0.7f), style)
        drawSparks(canvas, w, h, time, style, FAR)
        drawSparks(canvas, w, h, time, style, MID)
    }

    override fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        drawSparks(canvas, w, h, t.toDouble() * style.motionScale, style, NEAR)
    }

    private fun drawFire(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val dark = style.isDark
        val k = style.intensity
        val u = style.unit
        val flicker = 0.78f + 0.22f * noise1(time * 2.3, 51) + 0.10f * (noise1(time * 6.1, 52) - 0.5f)
        val rise = minOf(h * 0.62f, 380f * u)
        val sway = wander(time, 9.0, 0.2f) * 18f * u
        brush.at(canvas, GlowSprites.glow, w * 0.5f, h * 1.02f, w * 1.2f, rise * mix(0.95f, 1.05f, flicker), if (dark) 0x8E2F16 else 0xFFC9A0, k * flicker * if (dark) 0.44f else 0.60f)
        brush.at(canvas, GlowSprites.glow, w * 0.5f + sway, h * 1.04f, w * 0.75f, rise * 0.52f * flicker, if (dark) 0xD8662A else 0xFFB070, k * flicker * if (dark) 0.30f else 0.55f)
        for (i in 0 until 5) {
            val lick = noise1(time * (0.9 + i * 0.13) + i * 7, 53 + i)
            val x = w * (0.1f + 0.2f * i) + wander(time, 6.0 + i, i * 0.23f) * 20f * u
            val tall = rise * mix(0.20f, 0.42f, lick)
            brush.at(canvas, GlowSprites.clouds[i % 3], x, h + rise * 0.04f, w * 0.34f, tall, if (dark) 0xF08A3C else 0xFF9A4D, k * mix(0.18f, 0.42f, lick) * if (dark) 0.55f else 0.7f)
        }
    }

    private fun drawSmoke(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val reach = maxOf(w * 0.6f, 150f * style.unit)
        val color = if (style.isDark) 0x8C6F66 else 0xB79C90
        for (i in 0 until 4) {
            val turns = time / (30.0 + i * 4) + i * 0.25
            val age = (turns - floor(turns)).toFloat()
            val x = w * (0.2f + 0.2f * i) + wander(time, 26.0 + i * 5, i * 0.31f) * w * 0.22f
            val y = mix(h * 0.95f, -h * 0.1f, age)
            val alpha = smooth(0f, 0.25f, age) * (1f - smooth(0.5f, 1f, age)) * 0.15f * style.intensity
            val size = reach * mix(0.6f, 1.25f, age)
            brush.turned(canvas, GlowSprites.clouds[i % 3], x, y, size, size * 0.8f, age * 50f, color, alpha)
        }
    }

    private fun drawSparks(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle, layer: Layer) {
        val u = style.unit
        val dark = style.isDark
        val seeds = layer.seeds
        for (i in 0 until visibleCount(seeds, layer.count, w, h, style)) {
            val turns = time / (layer.seconds * mix(0.7f, 1.4f, seeds[i, 0])) + seeds[i, 1]
            val cycle = floor(turns)
            val age = (turns - cycle).toFloat()
            val life = cycle.toInt() * 89 + i
            val x = sparkX(seeds, i, life, age, w, u)
            val y = sparkY(life, age, h, u)
            val glowing = smooth(0f, 0.08f, age) * (1f - smooth(0.55f, 1f, age))
            val shimmer = 0.8f + 0.2f * wave(time, 0.7 + seeds[i, 3], seeds[i, 2])
            val light = glowing * shimmer * style.intensity * layer.alpha * if (dark) 1f else 0.85f
            if (light < 0.01f) continue
            val r = layer.radius * u * mix(0.7f, 1.35f, seeds[i, 4]) * mix(1.1f, 0.6f, age)
            val hot = heat(age, dark)
            if (layer.blurred) {
                brush.round(canvas, GlowSprites.glow, x, y, r * 2.6f, hot, light * 0.5f)
                brush.round(canvas, GlowSprites.blur, x, y, r, hot, light)
                continue
            }
            brush.round(canvas, GlowSprites.glow, x, y, r * 6f, if (dark) 0xE0561F else 0xFF8A3D, light * 0.34f)
            val before = age - 0.006f
            val dx = x - sparkX(seeds, i, life, before, w, u)
            val dy = y - sparkY(life, before, h, u)
            val stretch = (hypot(dx, dy) / (2.2f * u)).coerceIn(1f, 2.4f)
            brush.turned(canvas, GlowSprites.dot, x, y, r, r * stretch, atan2(dx, -dy) * 360f / TAU, hot, light)
        }
    }

    /** Hot air slows down as it climbs, so each spark starts quickly and then floats. */
    private fun sparkY(life: Int, age: Float, h: Float, u: Float): Float {
        val climb = 1f - (1f - age) * (1f - age) * (0.6f + 0.4f * (1f - age))
        return h + 8f * u - climb * h * mix(0.45f, 1.1f, hash01(life, 57))
    }

    private fun sparkX(seeds: Seeds, i: Int, life: Int, age: Float, w: Float, u: Float): Float {
        val home = mix(-0.04f, 1.04f, hash01(life, 58)) * w
        val curl = wave(age.toDouble(), 0.42 + seeds[i, 3] * 0.4, seeds[i, 2]) * mix(6f, 26f, seeds[i, 4]) * smooth(0f, 0.5f, age)
        return home + (curl + (hash01(life, 59) - 0.5f) * 90f * age) * u
    }

    private fun heat(age: Float, dark: Boolean): Int = if (dark) {
        if (age < 0.4f) mixColor(0xFFE3A0, 0xF59A45, age / 0.4f) else mixColor(0xF59A45, 0x9C3420, (age - 0.4f) / 0.6f)
    } else {
        if (age < 0.4f) mixColor(0xF0A020, 0xE36A1E, age / 0.4f) else mixColor(0xE36A1E, 0x9A3A28, (age - 0.4f) / 0.6f)
    }

    private class Layer(val count: Int, val radius: Float, val seconds: Float, val alpha: Float, val blurred: Boolean, seed: Int) {
        val seeds = Seeds(count * 3 / 2, 5, seed)
    }

    private companion object {
        val FAR = Layer(56, 0.95f, 11f, 0.65f, false, 501)
        val MID = Layer(34, 1.9f, 8f, 0.95f, false, 502)
        val NEAR = Layer(9, 9f, 6.5f, 0.27f, true, 503)
    }
}
