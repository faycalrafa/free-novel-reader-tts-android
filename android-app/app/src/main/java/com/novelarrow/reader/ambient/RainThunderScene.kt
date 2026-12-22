package com.novelarrow.reader.ambient

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor

/** Three rain depths under a slow storm sky, mist and ripples below, branching lightning now and then. */
internal class RainThunderScene : AmbientScene {
    private val brush = SpriteBrush()
    private val bolt = LightningBolt()
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init {
        GlowSprites.streak
        GlowSprites.fade
        GlowSprites.clouds
        GlowSprites.glow
    }

    override fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val u = style.unit
        val k = style.intensity
        val moved = t.toDouble() * style.motionScale
        val strike = strikes.latest(t.toDouble())
        val since = if (strike < 0) Float.MAX_VALUE else (t - strikes.startOf(strike)).toFloat()
        val flash = flashAt(since) * style.lightning
        val strikeX = w * if (hash01(strike, 71) < 0.5f) mix(0.12f, 0.36f, hash01(strike, 72)) else mix(0.62f, 0.90f, hash01(strike, 72))

        val sky = if (style.isDark) 0x34445F else 0x8A9BB5
        brush.rect(canvas, GlowSprites.fade, 0f, 0f, w, h * 0.75f, sky, k * if (style.isDark) 0.50f else 0.34f)
        drawClouds(canvas, w, h, moved, style, flash)
        if (flash > 0.004f) {
            val light = if (style.isDark) 0xB4C6E8 else 0xFFFFFF
            val reach = maxOf(w, h * 0.55f)
            brush.rect(canvas, GlowSprites.fade, 0f, 0f, w, h * 1.05f, light, k * flash * if (style.isDark) 0.08f else 0.42f)
            brush.at(canvas, GlowSprites.glow, strikeX, h * 0.02f, reach * 0.8f, reach * 0.5f, light, k * flash * if (style.isDark) 0.20f else 0.55f)
            bolt.draw(canvas, w, h, strike, strikeX, boltAt(since) * k * style.lightning, style)
        }
        drawLayer(canvas, w, h, moved, style, FAR, 0)
        drawMist(canvas, w, h, moved, style, flash)
        drawLayer(canvas, w, h, moved, style, MID, 1)
        drawRipples(canvas, w, h, t.toDouble() * mix(1f, style.motionScale, 0.6f), style)
    }

    override fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        drawLayer(canvas, w, h, t.toDouble() * style.motionScale, style, NEAR, 2)
    }

    private fun drawClouds(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle, flash: Float) {
        val base = if (style.isDark) 0x5F7291 else 0x7C8DA8
        val color = mixColor(base, if (style.isDark) 0xC2D2F0 else 0xE8EFFA, flash * 0.8f)
        val alpha = style.intensity * if (style.isDark) 0.26f + 0.14f * flash else 0.24f
        val reach = maxOf(w * 0.75f, 190f * style.unit)
        for (i in 0 until 5) {
            val span = w + reach * 2f
            val x = wrap(hash01(i, 5) * span + time * (3f + i * 1.1f) * style.unit, span.toDouble()) - reach
            val y = h * (0.015f + 0.045f * i) + wander(time, 41.0 + i * 7, i * 0.21f) * 8f * style.unit
            brush.at(canvas, GlowSprites.clouds[i % 3], x, y, reach, reach * 0.40f, color, alpha)
        }
    }

    private fun drawMist(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle, flash: Float) {
        val color = if (style.isDark) mixColor(0x7486A3, 0xB4C4E0, flash) else 0x93A3BB
        val reach = maxOf(w * 0.8f, 200f * style.unit)
        val height = minOf(h * 0.2f, 130f * style.unit)
        brush.at(canvas, GlowSprites.glow, w * 0.5f, h, w * 1.1f, height * 1.3f, color, style.intensity * 0.13f)
        for (i in 0 until 3) {
            val x = w * 0.5f + wander(time, 46.0 + i * 13, i * 0.29f) * w * 0.6f
            val breathe = 0.75f + 0.25f * wave(time, 17.0 + i * 5, i * 0.37f)
            val y = h - height * (0.05f + 0.28f * i)
            brush.at(canvas, GlowSprites.clouds[(i + 1) % 3], x, y, reach, height, color, style.intensity * breathe * 0.16f)
        }
    }

    /** All drops of a layer share one slant, so a single skew moves and tilts them together. */
    private fun drawLayer(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle, layer: Layer, id: Int) {
        val u = style.unit
        val slant = 0.13f + 0.07f * wander(time, 23.0, 0.1f) + 0.012f * id
        val margin = abs(slant) * h
        val color = if (style.isDark) layer.darkColor else layer.lightColor
        val count = visibleCount(layer.seeds, layer.count, w, h, style)
        canvas.save()
        canvas.skew(-slant, 0f)
        for (i in 0 until count) {
            val length = layer.length * u * mix(0.7f, 1.3f, layer.seeds[i, 1])
            val travel = h + length * 2f
            val turns = time * layer.speed * u * mix(0.85f, 1.15f, layer.seeds[i, 2]) / travel + layer.seeds[i, 0]
            val cycle = floor(turns)
            val y = (turns - cycle).toFloat() * travel - length
            val x = hash01(cycle.toInt() * 97 + i, 31 + id) * (w + margin)
            val alpha = layer.alpha * mix(0.45f, 1f, layer.seeds[i, 3]) * style.intensity
            val half = layer.width * u * 0.5f
            brush.rect(canvas, GlowSprites.streak, x - half, y, x + half, y + length, color, alpha)
        }
        canvas.restore()
    }

    private fun drawRipples(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val u = style.unit
        val color = if (style.isDark) 0xA9BBD6 else 0x5F7391
        val band = minOf(h * 0.10f, 70f * u)
        val count = visibleCount(ripples, 16, w, h, style)
        for (i in 0 until count) {
            val turns = time / mix(1.1f, 1.9f, ripples[i, 0]) + ripples[i, 1]
            val cycle = floor(turns)
            val age = (turns - cycle).toFloat()
            val depth = hash01(cycle.toInt() * 53 + i, 91)
            val x = hash01(cycle.toInt() * 53 + i, 92) * w
            val y = h - band * (1f - depth) - 3f * u
            val r = mix(1.5f, mix(7f, 17f, depth), 1f - (1f - age) * (1f - age)) * u
            val alpha = smooth(0f, 0.08f, age) * (1f - age) * (1f - age) * 0.42f * style.intensity
            ring.color = ((alpha * 255f).toInt() shl 24) or color
            ring.strokeWidth = mix(0.6f, 1.1f, depth) * u
            canvas.drawOval(x - r, y - r * 0.3f, x + r, y + r * 0.3f, ring)
        }
    }

    private class Layer(
        val count: Int, val speed: Float, val length: Float, val width: Float,
        val alpha: Float, val darkColor: Int, val lightColor: Int, seed: Int
    ) {
        val seeds = Seeds(count * 3 / 2, 4, seed)
    }

    private companion object {
        val FAR = Layer(165, 430f, 19f, 1.35f, 0.44f, 0x8FA3C2, 0x7C8FAE, 101)
        val MID = Layer(80, 680f, 36f, 2.0f, 0.56f, 0xA8BAD6, 0x64799B, 102)
        val NEAR = Layer(15, 980f, 82f, 3.2f, 0.28f, 0xC4D2E8, 0x6E83A6, 103)
        val ripples = Seeds(24, 2, 104)

        /** Strikes come 7 to 13 seconds apart. */
        val strikes = EventClock(period = 10f, jitter = 1.5f, seed = 105)

        /** Two pulses per strike with exponential decay, never more than two in a second. */
        fun flashAt(since: Float): Float {
            if (since > 4f) return 0f
            return pulse(since, 3.2f) * 0.75f + pulse(since - 0.38f, 2.1f)
        }

        fun boltAt(since: Float): Float =
            (pulse(since, 5f) * 0.7f + pulse(since - 0.38f, 3.0f)).coerceAtMost(1f)

        private fun pulse(since: Float, decay: Float): Float =
            if (since < 0f) 0f else smooth(0f, 0.05f, since) * exp(-decay * since)
    }
}

/** A tapered, branching bolt rebuilt from the strike number, then reused until the next strike. */
private class LightningBolt {
    private val brush = SpriteBrush()
    private val trunkX = FloatArray(POINTS)
    private val trunkY = FloatArray(POINTS)
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val xs = FloatArray(POINTS)
    private val ys = FloatArray(POINTS)
    private var builtStrike = -1
    private var builtW = 0f
    private var builtH = 0f

    fun draw(canvas: Canvas, w: Float, h: Float, strike: Int, x: Float, alpha: Float, style: AmbientStyle) {
        if (alpha < 0.01f) return
        val u = style.unit
        if (strike != builtStrike || w != builtW || h != builtH) build(w, h, strike, x, u)
        val glow = if (style.isDark) 0x8FA8E0 else 0x8C9FD6
        for (i in 1 until POINTS step 2) {
            val near = 1f - i / (POINTS * 1.3f)
            brush.round(canvas, GlowSprites.glow, trunkX[i], trunkY[i], 34f * u * near, glow, alpha * 0.17f * near)
        }
        halo.color = ((alpha * 34f).toInt() shl 24) or glow
        halo.strokeWidth = 4f * u
        canvas.drawPath(path, halo)
        fill.color = ((alpha * 225f).toInt() shl 24) or if (style.isDark) 0xE4ECFF else 0x5A6CA8
        canvas.drawPath(path, fill)
    }

    private fun build(w: Float, h: Float, strike: Int, startX: Float, u: Float) {
        builtStrike = strike
        builtW = w
        builtH = h
        path.rewind()
        val length = minOf(h * 0.52f, 330f * u)
        val lean = if (startX > w / 2f) -1f else 1f
        limb(startX, -8f * u, startX + lean * length * mix(0.05f, 0.3f, hash01(strike, 73)), length, 1.15f * u, 0.3f * u, strike * 8)
        xs.copyInto(trunkX)
        ys.copyInto(trunkY)
        for (b in 0 until 5) {
            val from = 7 + b * 5
            val side = if (hash01(strike * 8 + b, 74) < 0.5f) -1f else 1f
            val reach = length * mix(0.16f, 0.34f, hash01(strike * 8 + b, 75)) * (1f - b * 0.1f)
            limb(trunkX[from], trunkY[from], trunkX[from] + side * reach * mix(0.5f, 0.95f, hash01(strike * 8 + b, 76)), trunkY[from] + reach, 0.6f * u, 0.15f * u, strike * 8 + b + 1)
        }
    }

    /** Midpoint displacement between two ends, outlined as a strip that narrows towards its tip. */
    private fun limb(x0: Float, y0: Float, x1: Float, y1: Float, half0: Float, half1: Float, seed: Int) {
        xs[0] = x0; ys[0] = y0
        xs[POINTS - 1] = x1; ys[POINTS - 1] = y1
        var step = POINTS - 1
        while (step > 1) {
            val half = step / 2
            var i = half
            while (i < POINTS - 1) {
                val dx = xs[i + half] - xs[i - half]
                val dy = ys[i + half] - ys[i - half]
                val push = (hash01(seed * 41 + i, 77) - 0.5f) * 0.40f
                xs[i] = (xs[i + half] + xs[i - half]) / 2f - dy * push
                ys[i] = (ys[i + half] + ys[i - half]) / 2f + dx * push
                i += step
            }
            step = half
        }
        path.moveTo(xs[0] - half0, ys[0])
        for (i in 1 until POINTS) path.lineTo(xs[i] - mix(half0, half1, i / (POINTS - 1f)), ys[i])
        for (i in POINTS - 1 downTo 0) path.lineTo(xs[i] + mix(half0, half1, i / (POINTS - 1f)), ys[i])
        path.close()
    }

    private companion object {
        const val POINTS = 33
    }
}
