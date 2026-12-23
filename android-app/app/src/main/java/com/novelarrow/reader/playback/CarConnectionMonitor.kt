package com.novelarrow.reader.playback

import android.content.Context
import android.content.Intent
import android.service.media.MediaBrowserService
import androidx.annotation.MainThread
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.media3.session.MediaSession
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What the monitor needs to know about one controller of the media session. */
internal data class ConnectedController(val packageName: String, val isLegacy: Boolean)

/**
 * Knows whether the app is shown in a car right now. It is a process-wide object because a car
 * session and the playback service start and end independently of each other.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@MainThread
object CarConnectionMonitor {

    private const val TAG = "CarConnectionMonitor"

    /** Media3 reports controllers only on request, so they are read at this interval. */
    internal const val CONTROLLER_CHECK_MS = 1_000L

    /**
     * The hosts `BookReaderCarAppService` accepts. The system UI, Bluetooth and other phone apps
     * are controllers of the session too and must not count as a car.
     */
    private val CAR_HOST_PACKAGES = setOf(
        "com.google.android.projection.gearhead",
        "com.starfirger.BaiDroidAuto",
        "com.starForger.AutoDroid"
    )

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private var carSessions = 0
    private var projecting = false
    private var carControls = false
    private var legacyBrowserBound = false

    private var checkJob: Job? = null
    private var connectionType: LiveData<Int>? = null
    private val connectionObserver = Observer<Int> { type ->
        projecting = type == CarConnection.CONNECTION_TYPE_PROJECTION
        publish()
    }

    fun carSessionStarted() {
        carSessions++
        publish()
    }

    fun carSessionEnded() {
        carSessions = (carSessions - 1).coerceAtLeast(0)
        publish()
    }

    /** Starts watching for the playback service; [session] is read on the main thread. */
    internal fun startWatching(context: Context, session: () -> MediaSession?) {
        stopWatching()
        connectionType = CarConnection(context.applicationContext).type.also { it.observeForever(connectionObserver) }
        checkJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive) {
                onControllers(session()?.connectedControllers.orEmpty().map {
                    ConnectedController(
                        packageName = it.packageName,
                        isLegacy = it.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION
                    )
                })
                delay(CONTROLLER_CHECK_MS)
            }
        }
    }

    internal fun stopWatching() {
        checkJob?.cancel()
        checkJob = null
        connectionType?.removeObserver(connectionObserver)
        connectionType = null
        projecting = false
        carControls = false
        legacyBrowserBound = false
        publish()
    }

    /**
     * Media3 never drops a legacy media browser from its list, even after it disconnects, so legacy
     * entries count only while some client holds the legacy browser binding of the service.
     */
    internal fun onControllers(controllers: List<ConnectedController>) {
        carControls = controllers.any {
            it.packageName in CAR_HOST_PACKAGES && (!it.isLegacy || legacyBrowserBound)
        }
        publish()
    }

    internal fun onServiceBound(intent: Intent?) = setLegacyBrowserBound(intent, true)

    internal fun onServiceUnbound(intent: Intent?) = setLegacyBrowserBound(intent, false)

    private fun setLegacyBrowserBound(intent: Intent?, bound: Boolean) {
        if (intent?.action == MediaBrowserService.SERVICE_INTERFACE) legacyBrowserBound = bound
    }

    private fun publish() {
        val connected = carSessions > 0 || projecting || carControls
        if (connected == _isConnected.value) return
        AppLogger.i(TAG, "Car connected: $connected (sessions $carSessions, projection $projecting, controller $carControls)")
        _isConnected.value = connected
    }
}
