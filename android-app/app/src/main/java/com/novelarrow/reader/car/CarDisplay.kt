package com.novelarrow.reader.car

import android.app.Presentation
import android.content.Context
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.FrameMetrics
import android.view.Surface
import android.view.Window
import android.view.WindowManager
import androidx.car.app.SurfaceContainer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.novelarrow.reader.util.AppLanguage
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** What the host's own buttons leave free, as padding from the edges of the car surface. */
class CarAreas {
    /** Free right now. Grows while the driver pans, when the host hides its buttons. */
    var visible by mutableStateOf(PaddingValues())
        internal set

    /** Free at all times: content laid out in it does not jump when panning starts. */
    var stable by mutableStateOf(PaddingValues())
        internal set
}

/**
 * Draws Compose pages on the surface a car host hands over: the surface backs a private virtual
 * display, and a [Presentation] shows the pages there. Works without an activity. Main thread only.
 */
class CarDisplay(
    private val context: Context,
    private val scope: CoroutineScope,
    private val input: CarInput,
    private val meter: FrameRateMeter,
    private val content: @Composable (CarAreas) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val areas = CarAreas()

    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var dpi = 0
    private var visibleArea: Rect? = null
    private var stableArea: Rect? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var window: CarWindow? = null
    private var heartbeat: Job? = null
    private var languageWatch: Job? = null
    private var framesDrawn = 0

    fun show(container: SurfaceContainer) {
        release()
        val newSurface = container.surface
        AppLogger.i(TAG, "Surface ${container.width}x${container.height} at ${container.dpi} dpi, valid ${newSurface?.isValid}")
        if (newSurface == null || !newSurface.isValid || container.width <= 0 || container.height <= 0 || container.dpi <= 0) {
            AppLogger.w(TAG, "Surface ignored: nothing to draw on")
            return
        }
        surface = newSurface
        width = container.width
        height = container.height
        dpi = container.dpi
        updateAreas()
        try {
            openWindow(newSurface)
        } catch (e: RuntimeException) {
            // Refused display or window (WindowManager.InvalidDisplayException, SecurityException).
            AppLogger.e(TAG, "Cannot show the car window", e)
            release()
        }
    }

    private fun openWindow(newSurface: Surface) {
        val created = displayManager.createVirtualDisplay(
            "BookReaderCar", width, height, dpi, newSurface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
            displayCallback, handler
        )
        if (created == null) {
            AppLogger.e(TAG, "The system refused the virtual display")
            release()
            return
        }
        virtualDisplay = created
        displayManager.registerDisplayListener(displayListener, handler)
        val carWindow = CarWindow(context, created.display) { content(areas) }
        window = carWindow
        carWindow.show()
        carWindow.window?.let {
            it.addOnFrameMetricsAvailableListener(frameListener, handler)
            input.touchView = it.decorView
        }
        AppLogger.i(TAG, "Car window shown on display ${created.display.displayId}, state ${stateName(created.display)}")
        startHeartbeat(created.display)
        languageWatch = scope.launch { AppLanguage.changes.drop(1).collect { carWindow.showContent() } }
    }

    /** Lets go of the surface before it returns: the host destroys it right after. */
    fun release() {
        input.stopMotion()
        input.touchView = null
        heartbeat?.cancel()
        heartbeat = null
        languageWatch?.cancel()
        languageWatch = null
        window?.let {
            it.window?.removeFrameListener()
            it.close()
        }
        window = null
        virtualDisplay?.let {
            displayManager.unregisterDisplayListener(displayListener)
            it.surface = null
            it.release()
            AppLogger.i(TAG, "Car display released")
        }
        virtualDisplay = null
        surface?.release()
        surface = null
    }

    fun setVisibleArea(area: Rect) {
        AppLogger.i(TAG, "Visible area ${area.toShortString()}")
        visibleArea = Rect(area)
        updateAreas()
    }

    fun setStableArea(area: Rect) {
        AppLogger.i(TAG, "Stable area ${area.toShortString()}")
        stableArea = Rect(area)
        updateAreas()
    }

    private fun updateAreas() {
        areas.visible = toPadding(visibleArea)
        areas.stable = toPadding(stableArea ?: visibleArea)
    }

    private fun toPadding(area: Rect?): PaddingValues {
        if (area == null || area.isEmpty || dpi <= 0) return PaddingValues()
        val density = dpi / DisplayMetrics.DENSITY_DEFAULT.toFloat()
        fun toDp(px: Int) = (px.coerceAtLeast(0) / density).dp
        // The sides of the screen, whatever the layout direction.
        return PaddingValues.Absolute(toDp(area.left), toDp(area.top), toDp(width - area.right), toDp(height - area.bottom))
    }

    /** Shows whether the window still draws when nobody touches it, for example with the phone screen off. */
    private fun startHeartbeat(display: Display) {
        framesDrawn = 0
        heartbeat = scope.launch {
            while (true) {
                delay(HEARTBEAT_MS)
                meter.flush(SystemClock.uptimeMillis())
                AppLogger.d(TAG, "Alive: $framesDrawn frames in ${HEARTBEAT_MS / 1000} s, car display ${stateName(display)}, phone display ${phoneState()}")
                framesDrawn = 0
            }
        }
    }

    private fun phoneState(): String =
        displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.let(::stateName) ?: "unknown"

    private fun stateName(display: Display): String = when (display.state) {
        Display.STATE_ON -> "ON"
        Display.STATE_OFF -> "OFF"
        else -> "state ${display.state}"
    }

    private fun Window.removeFrameListener() {
        try {
            removeOnFrameMetricsAvailableListener(frameListener)
        } catch (e: IllegalArgumentException) {
            // The window failed before the listener was added.
            AppLogger.d(TAG, "No frame listener to remove: ${e.message}")
        }
    }

    private val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        framesDrawn++
        meter.onFrame(SystemClock.uptimeMillis(), metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000)
    }

    private val displayCallback = object : VirtualDisplay.Callback() {
        override fun onPaused() = AppLogger.w(TAG, "Car display paused by the system")
        override fun onResumed() = AppLogger.i(TAG, "Car display resumed by the system")
        override fun onStopped() = AppLogger.i(TAG, "Car display stopped by the system")
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val display = virtualDisplay?.display ?: return
            if (displayId != display.displayId && displayId != Display.DEFAULT_DISPLAY) return
            AppLogger.i(TAG, "Displays changed: car ${stateName(display)}, phone ${phoneState()}")
        }
    }

    private companion object {
        const val TAG = "CarDisplay"
        const val HEARTBEAT_MS = 5_000L
    }
}

/** The window on the virtual display. Gives Compose the owners an activity would. */
private class CarWindow(
    context: Context,
    display: Display,
    private val content: @Composable () -> Unit
) : Presentation(context, display), SavedStateRegistryOwner, ViewModelStoreOwner {

    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        val carWindow = checkNotNull(window) { "A presentation always has a window" }
        carWindow.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        carWindow.decorView.apply {
            setViewTreeLifecycleOwner(this@CarWindow)
            setViewTreeViewModelStoreOwner(this@CarWindow)
            setViewTreeSavedStateRegistryOwner(this@CarWindow)
        }
        showContent()
    }

    /** Builds the pages in the interface language, which can differ from the language of the phone. */
    fun showContent() {
        val localized = AppLanguage.context(context)
        setContentView(ComposeView(localized).apply {
            // Otherwise taken from the window, which follows the phone.
            layoutDirection = localized.resources.configuration.layoutDirection
            setContent(content)
        })
    }

    override fun onStart() {
        super.onStart()
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun close() {
        dismiss()
        // Never created if show() failed; a registry cannot go from INITIALIZED to DESTROYED.
        if (registry.currentState.isAtLeast(Lifecycle.State.CREATED)) registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
