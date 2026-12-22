package com.novelarrow.reader.ambient

import android.graphics.Canvas
import kotlin.math.ceil
import kotlin.math.floor

/** Fireflies wandering over a dark meadow, each breathing light on its own rhythm. */
internal class FirefliesScene : AmbientScene {
    private val brush = SpriteBrush()

    init {
        GlowSprites.dot
        GlowSprites.glow
        GlowSprites.bokeh
        GlowSprites.blur
        GlowSprites.grass
    }

    override fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        val time = t.toDouble() * style.motionScale
        drawFoliageLight(canvas, w, h, time, style)
        drawFlies(canvas, w, h, time, style, FAR)
        drawGrass(canvas, w, h, time, style, 0, 84f, if (style.isDark) 0x23392B else 0xBFD3BC, 0.85f)
        drawFlies(canvas, w, h, time, style, MID)
        drawGrass(canvas, w, h, time, style, 1, 60f, if (style.isDark) 0x15251B else 0x9FBB9D, 0.95f)
        drawGrass(canvas, w, h, time, style, 2, 38f, if (style.isDark) 0x0B140E else 0x86A787, 1f)
    }

    override fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) {
        if (!canDraw(w, h, style)) return
        drawFlies(canvas, w, h, t.toDouble() * style.motionScale, style, NEAR)
    }

    private fun drawFoliageLight(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle) {
        val dark = style.isDark
        val k = style.intensity
        val u = style.unit
        val haze = if (dark) 0x3F6B4C else 0xB9D6A8
        brush.at(canvas, GlowSprites.glow, w * 0.5f, h, w * 1.15f, minOf(h * 0.6f, 420f * u), haze, k * if (dark) 0.42f else 0.55f)
        brush.at(canvas, GlowSprites.glow, w * 0.85f, 0f, w * 0.9f, minOf(h * 0.45f, 300f * u), if (dark) 0x2E5148 else 0xCFE3CE, k * if (dark) 0.34f else 0.5f)
        for (i in 0 until visibleCount(leaves, 15, w, h, style)) {
            val r = mix(16f, 42f, leaves[i, 0]) * u
            val x = leaves[i, 1] * w + wander(time, 31.0 + i, leaves[i, 3]) * 12f * u
            val y = mix(0.02f, 0.98f, leaves[i, 2]) * h + wander(time, 37.0 + i, leaves[i, 4]) * 9f * u
            val breathe = 0.6f + 0.4f * wave(time, 9.0 + leaves[i, 4] * 8.0, leaves[i, 3])
            brush.round(canvas, GlowSprites.bokeh, x, y, r, if (dark) 0x6E9C6A else 0x9CC48C, k * breathe * if (dark) 0.055f else 0.12f)
        }
    }

    private fun drawFlies(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle, swarm: Swarm) {
        val u = style.unit
        val dark = style.isDark
        val halo = if (dark) 0xB9C75A else 0xEBCB55
        val core = if (dark) 0xF1F3B4 else 0xB98612
        val seeds = swarm.seeds
        for (i in 0 until visibleCount(seeds, swarm.count, w, h, style)) {
            val light = blink(time, seeds, i) * style.intensity
            if (light < 0.01f) continue
            val roam = swarm.roam * u
            val x = seeds[i, 0] * w + wander(time, 15.0 + seeds[i, 2] * 9.0, seeds[i, 3]) * roam
            val y = mix(0.06f, 0.94f, seeds[i, 1]) * h + wander(time, 12.0 + seeds[i, 3] * 8.0, seeds[i, 4]) * roam * 0.7f
            val r = swarm.radius * u * mix(0.75f, 1.3f, seeds[i, 5])
            brush.round(canvas, GlowSprites.glow, x, y, r * 9f, halo, light * swarm.halo)
            if (swarm.blurred) {
                brush.round(canvas, GlowSprites.blur, x, y, r * 3.4f, halo, light * 0.34f)
            } else {
                brush.round(canvas, GlowSprites.glow, x, y, r * 3.4f, halo, light * 0.55f)
                brush.round(canvas, GlowSprites.dot, x, y, r, core, light * swarm.core)
            }
        }
    }

    /** Quick eased rise, slow fade, then dark for a while; the length differs in every cycle. */
    private fun blink(time: Double, seeds: Seeds, i: Int): Float {
        val turns = time / mix(4.2f, 8.5f, seeds[i, 6]) + seeds[i, 4]
        val cycle = floor(turns)
        val age = (turns - cycle).toFloat()
        val until = mix(0.6f, 0.95f, hash01(cycle.toInt() * 61 + i, 33))
        val shimmer = 0.9f + 0.1f * wave(time, 1.3, seeds[i, 2])
        return smooth(0.02f, 0.26f, age) * (1f - smooth(until * 0.5f, until, age)) * shimmer
    }

    private fun drawGrass(canvas: Canvas, w: Float, h: Float, time: Double, style: AmbientStyle, row: Int, tall: Float, color: Int, alpha: Float) {
        val u = style.unit
        val height = minOf(tall * u, h * 0.22f)
        val width = height * 1.75f
        val step = width * 0.42f
        val count = ceil(w / step).toInt() + 2
        for (i in 0 until count) {
            val x = (i - 0.5f + hash01(i, 50 + row) * 0.6f) * step - width * 0.35f
            val scale = mix(0.72f, 1.12f, hash01(i, 60 + row))
            val breeze = wander(time - x / w * 1.6, 7.5, row * 0.2f) + 0.35f * wave(time, 2.9, hash01(i, 80 + row))
            canvas.save()
            canvas.translate(x, h)
            canvas.skew(-breeze * 0.085f, 0f)
            brush.rect(canvas, GlowSprites.grass[(i + row) % 3], 0f, -height * scale, width, 1f, color, alpha * style.intensity)
            canvas.restore()
        }
    }

    private class Swarm(
        val count: Int, val radius: Float, val roam: Float, val halo: Float, val core: Float, val blurred: Boolean, seed: Int
    ) {
        val seeds = Seeds(count * 3 / 2, 7, seed)
    }

    private companion object {
        val FAR = Swarm(26, 0.95f, 22f, 0.10f, 0.7f, false, 301)
        val MID = Swarm(17, 1.9f, 46f, 0.20f, 0.95f, false, 302)
        val NEAR = Swarm(5, 4.2f, 74f, 0.13f, 0f, true, 303)
        val leaves = Seeds(22, 5, 304)
    }
}
