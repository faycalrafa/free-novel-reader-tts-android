package com.novelarrow.reader.ambient

import android.graphics.Canvas
import com.novelarrow.reader.data.model.MediaCardAnimationTheme

/**
 * An ambient scene is a pure function of elapsed seconds: the same `t`, size and style always give
 * the same picture. The media card, the reader view and previews share it.
 *
 * [drawBackground] holds almost everything and goes behind text. [drawForeground] holds only a few
 * soft near particles and may go above it.
 *
 * An instance reuses its paints, so one instance must stay on one thread at a time.
 */
interface AmbientScene {
    fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle)
    fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle)
}

/**
 * @param isDark whether the canvas under the scene is dark
 * @param density multiplies the number of particles
 * @param intensity multiplies the opacity of everything
 * @param lightning multiplies the opacity of lightning and its flash, on top of [intensity]
 * @param motionScale multiplies the speed of movement; flashes and event timing stay in real time
 * @param unit pixels per dp
 */
data class AmbientStyle(
    val isDark: Boolean = true,
    val density: Float = 1f,
    val intensity: Float = 1f,
    val lightning: Float = 1f,
    val motionScale: Float = 1f,
    val unit: Float = 1f
)

object AmbientScenes {
    /**
     * Returns a new scene; keep it instead of calling this per frame. The first call for a theme
     * also builds its shared sprites, so prefer a background thread for it.
     */
    fun of(theme: MediaCardAnimationTheme): AmbientScene = when (theme) {
        MediaCardAnimationTheme.RAIN_THUNDER -> RainThunderScene()
        MediaCardAnimationTheme.SNOWFALL -> SnowfallScene()
        MediaCardAnimationTheme.FIREFLIES -> FirefliesScene()
        MediaCardAnimationTheme.STARLIGHT -> StarlightScene()
        MediaCardAnimationTheme.EMBERS -> EmbersScene()
        MediaCardAnimationTheme.NONE -> EmptyScene
    }
}

private object EmptyScene : AmbientScene {
    override fun drawBackground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) = Unit
    override fun drawForeground(canvas: Canvas, w: Float, h: Float, t: Float, style: AmbientStyle) = Unit
}
