package com.novelarrow.reader.playback

import com.novelarrow.reader.data.model.MediaCardAnimationTheme

internal data class MediaCardPalette(
    val bgColor: Int,
    val cardFillColor: Int,
    val accentColor: Int,
    val dividerColor: Int,
    val headerColor: Int,
    val mutedTextColor: Int,
    val currentTextColor: Int
)

/** Card colours: the app's dark canvas and card grey, each lightly tinted towards the theme. */
internal object MediaCardPalettes {
    private const val BASE = 0x111113
    private const val CARD = 0x1B1B1E
    private const val DIVIDER = 0x2A2A2E
    private const val MUTED = 0xB6B6BC
    private const val HEADER = 0xC2C2C8
    private const val TEXT = 0xF4F4F5

    private val rain = tinted(tint = 0x5B7FB8, accent = 0x9DB8DE)
    private val snow = tinted(tint = 0x7FA3C8, accent = 0xC3D8EC)
    private val fireflies = tinted(tint = 0x5F9466, accent = 0xCBD67C)
    private val starlight = tinted(tint = 0x7A72C4, accent = 0xB9B3EA)
    private val embers = tinted(tint = 0xB8603A, accent = 0xEBA56C)
    private val neutral = tinted(tint = BASE, accent = 0xD4D4D8, amount = 0f)

    fun paletteFor(theme: MediaCardAnimationTheme): MediaCardPalette = when (theme) {
        MediaCardAnimationTheme.RAIN_THUNDER -> rain
        MediaCardAnimationTheme.SNOWFALL -> snow
        MediaCardAnimationTheme.FIREFLIES -> fireflies
        MediaCardAnimationTheme.STARLIGHT -> starlight
        MediaCardAnimationTheme.EMBERS -> embers
        MediaCardAnimationTheme.NONE -> neutral
    }

    private fun tinted(tint: Int, accent: Int, amount: Float = 0.06f) = MediaCardPalette(
        bgColor = blend(BASE, tint, amount * 0.5f),
        cardFillColor = blend(CARD, tint, amount),
        accentColor = 0xFF000000.toInt() or accent,
        dividerColor = blend(DIVIDER, tint, amount * 2f),
        headerColor = blend(HEADER, tint, amount * 2f),
        mutedTextColor = blend(MUTED, tint, amount * 2f),
        currentTextColor = blend(TEXT, tint, amount * 0.5f)
    )

    private fun blend(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val a = from shr shift and 0xFF
            return (a + ((to shr shift and 0xFF) - a) * amount + 0.5f).toInt() shl shift
        }
        return 0xFF000000.toInt() or channel(16) or channel(8) or channel(0)
    }
}
