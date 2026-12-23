package com.novelarrow.reader.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Drives the animated media card. It draws only while a card is playing, the theme is not `NONE`,
 * the screen is on, battery saver is off and no car is connected. The scene clock stops with it and
 * continues where it stopped, so motion never restarts or jumps between paragraphs. While it is
 * stopped the last card stays as a still picture.
 *
 * Call every function on the main thread; [sceneSeconds] may be read from any thread.
 *
 * @param shownBitmap the bitmap the current notification refers to, which must not be drawn on
 * @param isCarConnected call [applyConditions] whenever its value changes
 * @param onFrame receives each finished frame on the main thread
 */
internal class CardAnimationController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val shownBitmap: () -> Bitmap?,
    private val isCarConnected: () -> Boolean = { false },
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
    private val render: (AutoParagraphCardInput, Float, Bitmap?) -> RenderedArtwork =
        AutoParagraphArtworkRenderer::renderAnimatedFrame,
    private val onFrame: (AutoParagraphCardInput, RenderedArtwork) -> Unit
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val frames = arrayOfNulls<Bitmap>(2)
    private var wanted: AutoParagraphCardInput? = null
    private var job: Job? = null
    private var receiverRegistered = false
    private var released = false

    private val clockLock = Any()
    private var clockBaseMs = 0L
    private var clockStartedAt = -1L

    private val conditionsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = applyConditions()
    }

    val isRunning: Boolean get() = job?.isActive == true

    fun sceneSeconds(): Float = synchronized(clockLock) {
        val running = if (clockStartedAt >= 0) elapsedMs() - clockStartedAt else 0L
        (clockBaseMs + running) / 1000f
    }

    /** Animates [input] from now on, or stops when it is null, paused or has no theme. */
    fun show(input: AutoParagraphCardInput?, isPlaying: Boolean) {
        if (released) return
        val next = input?.takeIf { isPlaying && it.animationTheme != MediaCardAnimationTheme.NONE }
        if (next == wanted && isRunning) return
        halt()
        wanted = next
        if (next != null) registerReceiver()
        applyConditions()
    }

    fun stop() {
        wanted = null
        halt()
    }

    fun release() {
        stop()
        released = true
        if (receiverRegistered) {
            context.unregisterReceiver(conditionsReceiver)
            receiverRegistered = false
        }
    }

    /** Starts or stops the motion to match the screen, battery saver and car. */
    fun applyConditions() {
        val input = wanted
        val allowed = input != null && powerManager.isInteractive && !powerManager.isPowerSaveMode &&
            !isCarConnected()
        if (!allowed) halt() else if (!isRunning) run(input!!)
    }

    private fun run(input: AutoParagraphCardInput) {
        val startedAt = elapsedMs()
        synchronized(clockLock) { clockStartedAt = startedAt }
        job = scope.launch {
            var due = startedAt + FRAME_INTERVAL_MS
            while (isActive) {
                delay((due - elapsedMs()).coerceAtLeast(1L))
                val frameStart = elapsedMs()
                val target = freeFrame()
                val rendered = render(input, sceneSeconds(), target)
                if (target == null) keepFrame(rendered.bitmap)
                // Waiting for the post means no finished frame is pending when the next one picks a bitmap.
                withContext(Dispatchers.Main) { onFrame(input, rendered) }
                due = nextFrameDue(frameStart, elapsedMs())
            }
        }
    }

    private fun halt() {
        job?.cancel()
        job = null
        synchronized(clockLock) {
            if (clockStartedAt >= 0) clockBaseMs += elapsedMs() - clockStartedAt
            clockStartedAt = -1L
        }
    }

    /** One of the two frame bitmaps that the notification does not hold, or null to allocate one. */
    private fun freeFrame(): Bitmap? = synchronized(frames) {
        val shown = shownBitmap()
        frames.firstOrNull { it != null && it !== shown }
    }

    private fun keepFrame(bitmap: Bitmap) = synchronized(frames) {
        val shown = shownBitmap()
        val slot = frames.indexOfFirst { it == null }.takeIf { it >= 0 } ?: frames.indexOfFirst { it !== shown }
        if (slot >= 0) frames[slot] = bitmap
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(context, conditionsReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    companion object {
        const val FRAME_INTERVAL_MS = 250L

        /** Frames keep a fixed grid from [frameStart]; slots missed by slow rendering are skipped. */
        internal fun nextFrameDue(frameStart: Long, now: Long): Long {
            val missed = (now - frameStart).coerceAtLeast(0L) / FRAME_INTERVAL_MS
            return frameStart + (missed + 1) * FRAME_INTERVAL_MS
        }
    }
}
