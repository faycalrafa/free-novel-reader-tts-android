package com.novelarrow.reader.ambient

import android.graphics.Canvas
import kotlin.math.cos
import kotlin.math.sin

/** A slowly turning night sky: drifting nebulae, three star depths and an occasional shooting star. */
internal class StarlightScene : AmbientScene {
    private val brush = SpriteBrush()

    init {
        GlowSprites.dot
        GlowSprites.glow
        GlowSprites.streak
        GlowSprites.sparkle
        GlowSprites.clouds
    }

    override fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val time = t.toDouble() * style.motionScale
        drawNebula(canvas, w, h, time, style)
        drawStars(canvas, w, h, time, style, far, 150, 0.55f, 1.15f, 0.75f, 0.9f)
        drawStars(canvas, w, h, time, style, mid, 48, 1.2f, 2.0f, 0.95f, 2.1f)
        drawShootingStar(canvas, w, h, t.toDouble(), style)
    }

    override fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val time = t.toDouble() * style.motionScale
        val u = style.unit
        for (i in 0 until visibleCount(near, 9, w, h, style)) {
            val x = driftX(near, i, time, w, 16f * u, 3.6f * u)
            val y = near[i, 1] * h + wander(time, 70.0, near[i, 3]) * 6f * u
            val light = twinkle(time, near, i, 5.5) * style.intensity
            val color = starColor(near[i, 4], style.isDark)
            val r = mix(7f, 13f, near[i, 2]) * u
            brush.round(canvas, GlowSprites.glow, x, y, r * 1.5f, if (style.isDark) 0x8C9BE8 else 0x9A9CE0, light * 0.22f)
            brush.round(canvas, GlowSprites.sparkle, x, y, r * mix(0.75f, 1f, light), color, light * 0.62f)
            brush.round(canvas, GlowSprites.dot, x, y, 1.5f * u, color, light * 0.85f)
        }
    }

    private fun drawNebula(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val dark = style.isDark
        val k = style.intensity
        val u = style.unit
        val reach = maxOf(w, minOf(h * 0.42f, 420f * u))
        val roam = 26f * u
        brush.at(canvas, GlowSprites.glow, w * 0.78f + wander(time, 83.0, 0.1f) * roam, h * 0.16f, reach * 0.95f, reach * 0.8f, if (dark) 0x474A94 else 0xC9C6F2, k * if (dark) 0.36f else 0.62f)
        brush.at(canvas, GlowSprites.glow, w * 0.12f, h * 0.86f + wander(time, 97.0, 0.6f) * roam, reach * 0.95f, reach * 0.8f, if (dark) 0x2E5A78 else 0xC5DDF0, k * if (dark) 0.28f else 0.62f)
        val turn = wander(time, 120.0, 0.3f) * 7f
        brush.turned(canvas, GlowSprites.clouds[0], w * 0.74f + wander(time, 67.0, 0.2f) * roam, h * 0.20f + wander(time, 91.0, 0.4f) * roam, reach * 0.95f, reach * 0.62f, -34f + turn, if (dark) 0x8A79C8 else 0xB9A9E6, k * if (dark) 0.34f else 0.42f)
        brush.turned(canvas, GlowSprites.clouds[1], w * 0.42f + wander(time, 79.0, 0.7f) * roam, h * 0.52f + wander(time, 71.0, 0.9f) * roam, reach * 0.95f, reach * 0.50f, -40f - turn, if (dark) 0x6C7CC4 else 0xAFB8EA, k * if (dark) 0.24f else 0.34f)
        brush.turned(canvas, GlowSprites.clouds[2], w * 0.20f + wander(time, 61.0, 0.5f) * roam, h * 0.82f + wander(time, 87.0, 0.8f) * roam, reach * 0.90f, reach * 0.60f, -30f + turn, if (dark) 0x5A8FB0 else 0xA6CFE2, k * if (dark) 0.22f else 0.38f)
    }

    private fun drawStars(
        canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle,
        seeds: Seeds, base: Int, small: Float, large: Float, strength: Float, speed: Float
    ) {
        val u = style.unit
        for (i in 0 until visibleCount(seeds, base, w, h, style)) {
            val r = mix(small, large, seeds[i, 2] * seeds[i, 2]) * u
            val x = driftX(seeds, i, time, w, r, speed * u)
            val y = seeds[i, 1] * h + wander(time, 80.0, 0.4f) * speed * 3f * u
            val light = mix(0.35f, 1f, twinkle(time, seeds, i, 3.4)) * mix(0.4f, 1f, seeds[i, 5]) * strength * if (style.isDark) 1f else 0.7f
            brush.round(canvas, GlowSprites.dot, x, y, r, starColor(seeds[i, 4], style.isDark), light * style.intensity)
        }
    }

    private fun drawShootingStar(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val index = shootingStars.latest(time)
        if (index < 0) return
        val age = ((time - shootingStars.startOf(index)) / FLIGHT_SECONDS).toFloat()
        if (age >= 1f) return
        val u = style.unit
        val toLeft = hash01(index, 41) < 0.5f
        val slope = mix(24f, 42f, hash01(index, 42))
        val degrees = if (toLeft) 180f - slope else slope
        val dx = cos(degrees * TAU / 360f)
        val dy = sin(degrees * TAU / 360f)
        val path = mix(210f, 300f, hash01(index, 43)) * u
        val eased = 1f - (1f - age) * (1f - age)
        val startX = if (toLeft) mix(0.55f, 0.95f, hash01(index, 44)) else mix(0.05f, 0.45f, hash01(index, 44))
        val x = startX * w + dx * path * eased
        val y = mix(0.05f, 0.34f, hash01(index, 45)) * h + dy * path * eased
        val light = smooth(0f, 0.18f, age) * (1f - smooth(0.45f, 1f, age)) * style.intensity
        val tail = mix(30f, 120f, smooth(0f, 0.5f, age)) * u
        val color = if (style.isDark) 0xDDE4FF else 0x6468C4
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(degrees - 90f)
        brush.rect(canvas, GlowSprites.streak, -2.2f * u, -tail, 2.2f * u, 2f * u, color, light * 0.9f)
        canvas.restore()
        brush.round(canvas, GlowSprites.glow, x, y, 9f * u, color, light * 0.45f)
        brush.round(canvas, GlowSprites.dot, x, y, 1.6f * u, color, light)
    }

    private fun driftX(seeds: Seeds, i: Int, time: Double, w: Float, margin: Float, speed: Float): Float {
        val span = w + margin * 2f
        val moved = (time + wander(time, 53.0, 0.2f) * 6f) * speed
        return wrap(seeds[i, 0] * span - moved, span.toDouble()) - margin
    }

    private fun twinkle(time: Double, seeds: Seeds, i: Int, period: Double): Float {
        val slow = wave(time, period * (0.7 + seeds[i, 3]), seeds[i, 4])
        val quick = wave(time, period * 0.37 * (0.8 + seeds[i, 5]), seeds[i, 3])
        val light = (0.5f + 0.34f * slow + 0.16f * quick).coerceIn(0f, 1f)
        return light * light * (3f - 2f * light)
    }

    private fun starColor(pick: Float, dark: Boolean): Int = when {
        pick < 0.62f -> if (dark) 0xE8ECFF else 0x5D62B8
        pick < 0.82f -> if (dark) 0xB9C6FF else 0x4F78B8
        else -> if (dark) 0xFFE3C4 else 0x9A6FB4
    }

    private companion object {
        const val FLIGHT_SECONDS = 1.5f
        val far = Seeds(230, 6, 401)
        val mid = Seeds(72, 6, 402)
        val near = Seeds(14, 6, 403)

        /** Shooting stars come 6 to 11 seconds apart. */
        val shootingStars = EventClock(period = 8.5f, jitter = 1.25f, seed = 404)
    }
}
