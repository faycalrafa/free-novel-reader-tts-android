package com.novelarrow.reader.ui.ambient

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.novelarrow.reader.ambient.AmbientScene
import com.novelarrow.reader.ambient.AmbientScenes
import com.novelarrow.reader.ambient.AmbientStyle
import com.novelarrow.reader.ambient.smooth
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val FADE_IN_SECONDS = 0.9f
private const val FADE_OUT_SECONDS = 0.7f

/** Where the clock starts, and the moment of the still frame: every scene is full and no lightning strikes. */
internal const val AMBIENT_START_SECONDS = 12f

/** A hidden scene older than this starts again, because a Float clock gets coarse after many hours. */
private const val RESTART_AFTER_SECONDS = 3_600f

/**
 * Softer than the media card, because running text lies on top. Lightning would cross the lines of
 * text, so it stays below 45 % of the card's strength.
 */
internal fun readerAmbientStyle(theme: MediaCardAnimationTheme, isDark: Boolean): AmbientStyle =
    if (theme == MediaCardAnimationTheme.RAIN_THUNDER) {
        AmbientStyle(isDark = isDark, density = 1.3f, intensity = if (isDark) 0.58f else 0.55f, lightning = 0.62f, motionScale = 0.7f)
    } else {
        AmbientStyle(isDark = isDark, intensity = if (isDark) 0.62f else 0.55f, motionScale = 0.7f)
    }

/**
 * Draws [theme] while [active], fading in and out. Time and opacity are read only while drawing, so
 * a frame causes no recomposition, and the frame loop ends once the scene has faded out, when the
 * screen is not resumed, or when the view is composed but not placed. Under the notification shade or
 * a dialog the window has no focus, and the scene holds its last frame instead of drawing unseen.
 *
 * @param style look of the scene; its `isDark` and `unit` are set here
 * @param widthInUnits scales the scene so that this many of its units span the width; 0 keeps real dp
 * @param motionAllowed when false, an active scene is one still frame
 */
@Composable
fun AmbientBackground(
    theme: MediaCardAnimationTheme,
    active: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    style: AmbientStyle = readerAmbientStyle(theme, isDark),
    widthInUnits: Float = 0f,
    motionAllowed: Boolean = rememberAmbientMotionAllowed()
) {
    // The old scene stays until the new one is built.
    val scene by produceState<AmbientScene?>(null, theme) {
        value = withContext(Dispatchers.Default) { AmbientScenes.of(theme) }
    }
    val clock = remember { AmbientClock() }
    var isPlaced by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isReady = scene != null && isPlaced
    // A still frame costs nothing, so only motion waits for focus.
    val isSeen = LocalWindowInfo.current.isWindowFocused || !motionAllowed

    LaunchedEffect(lifecycle, isReady, isSeen, active, motionAllowed) {
        if (isReady && isSeen) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { clock.run(active, motionAllowed) }
        }
    }

    // Its own layer, so a new frame does not redraw the text above it.
    Canvas(modifier.onPlaced { isPlaced = true }.graphicsLayer { clip = true }) {
        val opacity = clock.opacity
        val current = scene
        if (opacity > 0f && current != null) {
            val unit = if (widthInUnits > 0f) size.width / widthInUnits else density
            val look = style.copy(isDark = isDark, unit = unit, intensity = style.intensity * smooth(0f, 1f, opacity))
            drawIntoCanvas {
                current.drawBackground(it.nativeCanvas, size.width, size.height, clock.seconds, look)
                current.drawForeground(it.nativeCanvas, size.width, size.height, clock.seconds, look)
            }
        }
    }
}

/** Seconds of the scene and its opacity. Only the draw phase may read them. */
internal class AmbientClock {
    var seconds by mutableFloatStateOf(AMBIENT_START_SECONDS)
        private set
    var opacity by mutableFloatStateOf(0f)
        private set

    /** Returns when nothing has to move any more; while [active] with motion it runs until cancelled. */
    suspend fun run(active: Boolean, motionAllowed: Boolean) {
        if (!motionAllowed) {
            opacity = if (active) 1f else 0f
            return
        }
        if (opacity == 0f && seconds > RESTART_AFTER_SECONDS) seconds = AMBIENT_START_SECONDS
        var elapsed = seconds.toDouble()
        var last = -1L
        while (active || opacity > 0f) {
            withFrameNanos { now ->
                // A late frame moves the scene on by at most 0.1 s, so nothing leaps.
                val step = if (last < 0) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                last = now
                elapsed += step
                seconds = elapsed.toFloat()
                opacity = if (active) (opacity + step / FADE_IN_SECONDS).coerceAtMost(1f)
                else (opacity - step / FADE_OUT_SECONDS).coerceAtLeast(0f)
            }
        }
    }
}
