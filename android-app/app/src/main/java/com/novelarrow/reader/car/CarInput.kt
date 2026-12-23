package com.novelarrow.reader.car

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.withFrameNanos
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Log tag of everything the car host sends. */
internal const val CAR_INPUT_TAG = "CarInput"

/** What a drag or fling on the car screen moves: the list or web page now showing. */
interface CarScrollTarget {
    /** Scrolls by pixels, positive towards the end. Returns the pixels it really moved. */
    fun scrollBy(dx: Float, dy: Float): Float
}

/**
 * Turns the host's gestures into scrolling and touches. Main thread only.
 *
 * Signs follow the host: a scroll distance is "previous minus current" (positive when the finger moves
 * up), a fling velocity is the finger's own (negative when it moves up).
 */
class CarInput(
    private val scope: CoroutineScope,
    private val meter: FrameRateMeter,
    private val now: () -> Long = SystemClock::uptimeMillis
) {
    /** The page that scrolls; set by the page while it is shown. */
    var target: CarScrollTarget? = null

    /** The root view that receives taps; set while the car window is shown. */
    var touchView: View? = null

    private var motion: Job? = null
    private var autoScrolling = false
    private var lastScrollAt = Long.MIN_VALUE / 2

    fun onScroll(distanceX: Float, distanceY: Float) {
        // One line per gesture: logging each of the 60 events a second would slow the scrolling down.
        val at = now()
        if (at - lastScrollAt > GESTURE_GAP_MS) log("scroll started: $distanceX, $distanceY")
        lastScrollAt = at
        stopMotion()
        scroll(distanceX, distanceY)
    }

    fun onFling(velocityX: Float, velocityY: Float) {
        log("fling: $velocityX, $velocityY px/s")
        stopMotion()
        motion = scope.launch {
            var last = 0f
            AnimationState(initialValue = 0f, initialVelocity = -velocityY)
                .animateDecay(exponentialDecay(absVelocityThreshold = MIN_FLING_PX_PER_S)) {
                    val step = value - last
                    last = value
                    // Stops at either end of the page instead of running on against it.
                    if (abs(step - scroll(0f, step)) > END_TOLERANCE_PX) cancelAnimation()
                }
        }
    }

    fun onScale(focusX: Float, focusY: Float, factor: Float) = log("scale (not used): $factor at $focusX, $focusY")

    fun onClick(x: Float, y: Float) {
        log("click: $x, $y")
        stopMotion()
        val view = touchView
        if (view == null) {
            AppLogger.w(CAR_INPUT_TAG, "Click dropped: no car window")
            return
        }
        val downAt = now()
        send(view, MotionEvent.ACTION_DOWN, downAt, x, y)
        scope.launch {
            delay(TAP_MS)
            send(view, MotionEvent.ACTION_UP, downAt, x, y)
        }
    }

    /** Scrolls the page without a finger, to measure the frame rate while the phone screen is off. */
    fun toggleAutoScroll() {
        val start = !autoScrolling
        stopMotion()
        log("auto scroll: $start")
        if (!start) return
        autoScrolling = true
        motion = scope.launch {
            while (true) {
                withFrameNanos { }
                scroll(0f, AUTO_SCROLL_PX)
            }
        }
    }

    fun stopMotion() {
        autoScrolling = false
        motion?.cancel()
        motion = null
    }

    private fun scroll(dx: Float, dy: Float): Float {
        meter.onScrollStep(now())
        return target?.scrollBy(dx, dy) ?: 0f
    }

    private fun send(view: View, action: Int, downAt: Long, x: Float, y: Float) {
        val event = MotionEvent.obtain(downAt, now(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        val handled = view.dispatchTouchEvent(event)
        event.recycle()
        if (action == MotionEvent.ACTION_DOWN) log("click handled by the page: $handled")
    }

    private fun log(message: String) = AppLogger.i(CAR_INPUT_TAG, message)

    private companion object {
        const val GESTURE_GAP_MS = 400L
        const val TAP_MS = 50L
        const val MIN_FLING_PX_PER_S = 20f
        const val END_TOLERANCE_PX = 1f
        const val AUTO_SCROLL_PX = 4f
    }
}

/**
 * Frames drawn per second while the page scrolls. Fed with scroll steps and with frames the car window
 * really drew. [report] gets one line a second, and one when the scrolling ends.
 */
class FrameRateMeter(private val report: (String) -> Unit = { AppLogger.i(TAG, it) }) {
    private var active = false
    private var startAt = 0L
    private var lastStepAt = 0L
    private var steps = 0
    private var frames = 0
    private var slowFrames = 0
    private var worstMs = 0L

    fun onScrollStep(nowMs: Long) {
        flush(nowMs)
        if (!active) begin(nowMs)
        steps++
        lastStepAt = nowMs
    }

    fun onFrame(nowMs: Long, durationMs: Long) {
        flush(nowMs)
        if (!active) return
        frames++
        if (durationMs > FRAME_BUDGET_MS) slowFrames++
        worstMs = maxOf(worstMs, durationMs)
    }

    /** Reports a full second, or the rest once scrolling has stopped. Also called on a timer. */
    fun flush(nowMs: Long) {
        if (!active) return
        val stopped = nowMs - lastStepAt > IDLE_MS
        if (!stopped && nowMs - startAt < WINDOW_MS) return
        val elapsed = (if (stopped) lastStepAt else nowMs) - startAt
        // Too short to give a rate that means anything.
        if (elapsed >= MIN_REPORT_MS) {
            report(
                "scrolling: ${frames * 1000L / elapsed} fps ($frames frames, $steps steps in $elapsed ms, " +
                    "$slowFrames over $FRAME_BUDGET_MS ms, worst $worstMs ms)"
            )
        }
        active = false
        if (!stopped) begin(nowMs)
    }

    private fun begin(nowMs: Long) {
        active = true
        startAt = nowMs
        lastStepAt = nowMs
        steps = 0
        frames = 0
        slowFrames = 0
        worstMs = 0L
    }

    private companion object {
        const val TAG = "CarFrames"
        const val WINDOW_MS = 1000L
        const val IDLE_MS = 250L
        const val MIN_REPORT_MS = 200L
        const val FRAME_BUDGET_MS = 16L
    }
}
