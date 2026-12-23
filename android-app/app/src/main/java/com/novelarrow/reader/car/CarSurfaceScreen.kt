package com.novelarrow.reader.car

import androidx.activity.OnBackPressedCallback
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.runtime.snapshotFlow
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.novelarrow.reader.R
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * The template around the car surface. NavigationTemplate is the one that leaves the surface free;
 * without a routing card only the two strips cover it, and [Action.PAN] makes the host send drags.
 */
class CarSurfaceScreen(carContext: CarContext, private val navigator: CarNavigator) : Screen(carContext) {

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            navigator.back()
        }
    }

    init {
        carContext.onBackPressedDispatcher.addCallback(this, backCallback)
        // The host's back button goes up a page first, and leaves the app from the reader.
        lifecycleScope.launch { snapshotFlow { navigator.canGoBack }.collect { backCallback.isEnabled = it } }
        lifecycleScope.launch {
            AudioPlaybackCoordinator.isPlayingState.drop(1).collect { invalidate() }
        }
    }

    override fun onGetTemplate(): Template = NavigationTemplate.Builder()
        .setActionStrip(ActionStrip.Builder().addAction(playPauseAction()).build())
        .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
        .setPanModeListener { panning -> AppLogger.i(CAR_INPUT_TAG, "pan mode: $panning") }
        .build()

    private fun playPauseAction(): Action {
        val icon = if (AudioPlaybackCoordinator.isPlaying) R.drawable.ic_toolbar_pause else R.drawable.ic_toolbar_play
        return Action.Builder()
            .setIcon(
                CarIcon.Builder(IconCompat.createWithResource(carContext, icon))
                    .setTint(CarColor.DEFAULT)
                    .build()
            )
            .setOnClickListener(::togglePlayback)
            .build()
    }

    private fun togglePlayback() {
        AppLogger.i(CAR_INPUT_TAG, "play or pause pressed")
        AudioPlaybackCoordinator.togglePlayPause()
    }
}
