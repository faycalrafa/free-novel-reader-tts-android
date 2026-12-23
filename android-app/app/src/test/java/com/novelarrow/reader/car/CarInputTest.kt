package com.novelarrow.reader.car

import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.MonotonicFrameClock
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CarInputTest {

    private class FakePage(private val end: Float = Float.MAX_VALUE) : CarScrollTarget {
        var position = 0f
        var calls = 0
        override fun scrollBy(dx: Float, dy: Float): Float {
            calls++
            val to = (position + dy).coerceIn(0f, end)
            return (to - position).also { position = to }
        }
    }

    private data class Touch(val action: Int, val x: Float, val y: Float, val downTime: Long)

    private class TouchRecorder : View(ApplicationProvider.getApplicationContext()) {
        val touches = mutableListOf<Touch>()
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            touches += Touch(event.action, event.x, event.y, event.downTime)
            return true
        }
    }

    /** A 60 Hz screen on the test's virtual time. */
    private class TestFrameClock(private val scope: TestScope) : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(16)
            return onFrame(scope.testScheduler.currentTime * 1_000_000)
        }
    }

    private fun TestScope.newInput(meter: FrameRateMeter = FrameRateMeter {}) = CarInput(
        CoroutineScope(backgroundScope.coroutineContext + TestFrameClock(this)), meter, { testScheduler.currentTime }
    )

    @Test
    fun scrollMovesThePageByTheHostsDistance() = runTest {
        val page = FakePage()
        val input = newInput().apply { target = page }
        input.onScroll(0f, 120f)
        input.onScroll(0f, -20f)
        assertEquals(100f, page.position, 0.01f)
    }

    @Test
    fun upwardFlingScrollsForwardAndDecays() = runTest {
        val page = FakePage()
        val input = newInput().apply { target = page }
        input.onFling(0f, -2000f)
        advanceTimeBy(100)
        val early = page.position
        advanceTimeBy(10_000)
        val end = page.position
        assertTrue("moved $early early", early > 0f)
        assertTrue("moved $end in total", end > early && end < 2000f)
        val calls = page.calls
        advanceTimeBy(1_000)
        assertEquals("the fling has ended", calls, page.calls)
    }

    @Test
    fun flingStopsAtTheEndOfThePage() = runTest {
        val page = FakePage(end = 50f)
        val input = newInput().apply { target = page }
        input.onFling(0f, -4000f)
        advanceTimeBy(200)
        val calls = page.calls
        assertEquals(50f, page.position, 0.01f)
        advanceTimeBy(5_000)
        assertEquals(calls, page.calls)
    }

    @Test
    fun aNewDragStopsTheFling() = runTest {
        val page = FakePage()
        val input = newInput().apply { target = page }
        input.onFling(0f, -4000f)
        advanceTimeBy(100)
        input.onScroll(0f, 10f)
        val stoppedAt = page.position
        advanceTimeBy(5_000)
        assertEquals(stoppedAt, page.position, 0.01f)
    }

    @Test
    fun clickSendsDownThenUpAtTheSamePoint() = runTest {
        val view = TouchRecorder()
        val input = newInput().apply { touchView = view }
        advanceTimeBy(500)
        input.onClick(300f, 40f)
        assertEquals(listOf(Touch(MotionEvent.ACTION_DOWN, 300f, 40f, 500L)), view.touches)
        advanceTimeBy(100)
        assertEquals(Touch(MotionEvent.ACTION_UP, 300f, 40f, 500L), view.touches.last())
        assertEquals(2, view.touches.size)
    }

    @Test
    fun inputWithoutAPageOrWindowDoesNotFail() = runTest {
        val input = newInput()
        input.onScroll(0f, 10f)
        input.onFling(0f, -1000f)
        input.onScale(1f, 1f, 1.2f)
        input.onClick(1f, 1f)
        advanceUntilIdle()
    }

    @Test
    fun meterReportsFramesPerSecondWhileScrolling() {
        val reports = mutableListOf<String>()
        val meter = FrameRateMeter { reports += it }
        meter.onFrame(0, 5)
        for (now in 0L..1000L step 20) {
            meter.onScrollStep(now)
            meter.onFrame(now + 1, if (now == 500L) 40 else 5)
        }
        assertEquals(1, reports.size)
        assertTrue(reports[0], reports[0].startsWith("scrolling: 50 fps") && reports[0].contains("1 over 16 ms, worst 40 ms"))
    }

    @Test
    fun meterReportsAShortScrollOnceItHasStopped() {
        val reports = mutableListOf<String>()
        val meter = FrameRateMeter { reports += it }
        for (now in 0L..400L step 20) meter.onScrollStep(now)
        meter.flush(5_000)
        meter.flush(10_000)
        assertEquals(1, reports.size)
        assertTrue(reports[0], reports[0].startsWith("scrolling: 0 fps (0 frames, 21 steps in 400 ms"))
    }
}
