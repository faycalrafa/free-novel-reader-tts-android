package com.novelarrow.reader.car

import android.content.Intent
import android.graphics.Rect
import androidx.car.app.AppManager
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** One connection to a car: owns the car display and its input, from connect to disconnect. */
class CarSession : Session() {

    // AndroidUiDispatcher carries the frame clock that flings run on.
    private val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
    private val meter = FrameRateMeter()
    private val input = CarInput(scope, meter)
    private var display: CarDisplay? = null

    init {
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            AppLogger.i(TAG, "Session $event")
            when (event) {
                Lifecycle.Event.ON_CREATE -> connectSurface()
                Lifecycle.Event.ON_DESTROY -> {
                    display?.release()
                    display = null
                    scope.cancel()
                }
                else -> Unit
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen = CarSurfaceScreen(carContext)

    private fun connectSurface() {
        val carDisplay = CarDisplay(carContext.applicationContext, scope, input, meter)
        display = carDisplay
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback(carDisplay))
    }

    /** The library delivers all of these on the main thread. */
    private fun surfaceCallback(carDisplay: CarDisplay) = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) = carDisplay.show(surfaceContainer)

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) = carDisplay.release()

        override fun onVisibleAreaChanged(visibleArea: Rect) = carDisplay.setVisibleArea(visibleArea)

        override fun onStableAreaChanged(stableArea: Rect) = carDisplay.setStableArea(stableArea)

        override fun onScroll(distanceX: Float, distanceY: Float) = input.onScroll(distanceX, distanceY)

        override fun onFling(velocityX: Float, velocityY: Float) = input.onFling(velocityX, velocityY)

        override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) =
            input.onScale(focusX, focusY, scaleFactor)

        override fun onClick(x: Float, y: Float) = input.onClick(x, y)
    }

    private companion object {
        const val TAG = "CarSession"
    }
}
