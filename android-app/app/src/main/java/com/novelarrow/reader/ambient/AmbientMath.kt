package com.novelarrow.reader.ambient

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal const val TAU = (2.0 * PI).toFloat()

/** Reader page of a common phone in dp; particle counts are tuned for this area. */
private const val REFERENCE_AREA_DP = 393f * 851f

/** Immutable random numbers in 0..1, one row per particle. */
internal class Seeds(val size: Int, private val columns: Int, seed: Int) {
    private val values = Random(seed).let { rng -> FloatArray(size * columns) { rng.nextFloat() } }
    operator fun get(row: Int, column: Int): Float = values[row * columns + column]
}

internal fun hash01(a: Int, b: Int): Float {
    var h = a * 374761393 + b * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777216f
}

internal fun mix(from: Float, to: Float, f: Float): Float = from + (to - from) * f

internal fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val f = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return f * f * (3f - 2f * f)
}

/** Position of [x] inside a loop of [length], always in 0 until length. Double keeps long sessions smooth. */
internal fun wrap(x: Double, length: Double): Float = (x - floor(x / length) * length).toFloat()

/** Sine of a period in seconds, exact for large times. */
internal fun wave(time: Double, period: Double, phase: Float): Float {
    val turns = time / period + phase
    return sin((turns - floor(turns)).toFloat() * TAU)
}

/** Slow irregular movement in about -1..1: three sines whose periods never line up. */
internal fun wander(time: Double, period: Double, phase: Float): Float =
    wave(time, period, phase) * 0.55f +
        wave(time, period * 0.437, phase * 1.7f) * 0.28f +
        wave(time, period * 1.713, phase * 2.3f) * 0.17f

/** Smooth 1D value noise in 0..1. */
internal fun noise1(x: Double, seed: Int): Float {
    val cell = floor(x)
    val f = (x - cell).toFloat()
    val i = cell.toInt()
    return mix(hash01(i, seed), hash01(i + 1, seed), f * f * (3f - 2f * f))
}

internal fun mixColor(from: Int, to: Int, f: Float): Int {
    val r = mix((from shr 16 and 0xFF).toFloat(), (to shr 16 and 0xFF).toFloat(), f).toInt()
    val g = mix((from shr 8 and 0xFF).toFloat(), (to shr 8 and 0xFF).toFloat(), f).toInt()
    val b = mix((from and 0xFF).toFloat(), (to and 0xFF).toFloat(), f).toInt()
    return (r shl 16) or (g shl 8) or b
}

/** How many of [seeds] to draw; [base] is the count for a phone page at density 1. */
internal fun visibleCount(seeds: Seeds, base: Int, w: Float, h: Float, style: AmbientStyle): Int {
    val area = w * h / (style.unit * style.unit) / REFERENCE_AREA_DP
    return (base * style.density * sqrt(area).coerceIn(0.4f, 1.5f)).roundToInt().coerceIn(0, seeds.size)
}

internal fun canDraw(w: Float, h: Float, style: AmbientStyle): Boolean =
    w >= 1f && h >= 1f && style.unit > 0f && style.intensity > 0f

/** Rare events (lightning, shooting stars) whose gaps lie in `period - 2 * jitter .. period + 2 * jitter`. */
internal class EventClock(private val period: Float, private val jitter: Float, private val seed: Int) {
    fun startOf(index: Int): Double =
        (index + 0.5) * period + (hash01(index, seed) - 0.5) * 2.0 * jitter

    /** Index of the latest event started at [time], or -1 before the first. */
    fun latest(time: Double): Int {
        var index = floor(time / period).toInt() + 1
        while (index >= 0 && startOf(index) > time) index--
        return index.coerceAtLeast(-1)
    }
}
