package com.novelarrow.reader.car.ui

import android.os.SystemClock
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.novelarrow.reader.R
import com.novelarrow.reader.car.CarInput
import com.novelarrow.reader.car.CarServices
import com.novelarrow.reader.car.FollowController
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.ui.browser.BrowserScreenKind
import com.novelarrow.reader.ui.browser.BrowserSession
import kotlinx.coroutines.delay

/**
 * The real page of the open tab. The browser reads it, highlights the spoken paragraph and scrolls to it,
 * as on the phone; scrolling by hand holds that until the user goes back to the voice.
 */
@Composable
internal fun CarWebPage(services: CarServices, progress: PlaybackProgress, input: CarInput, isShown: Boolean) {
    val browser = services.browser
    val state by browser.uiState.collectAsState()
    val follow = remember { FollowController(SystemClock::uptimeMillis) }
    val isPlaying by rememberUpdatedState(progress.isPlaying)

    ScrollTarget(input, follow, enabled = isShown) { dy ->
        follow.onScrolledByHand()
        BrowserSession.currentWebView()?.scrollWithin(dy) ?: 0f
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            follow.check(isPlaying)
        }
    }
    LaunchedEffect(follow.isFollowing) {
        browser.holdPageScroll = !follow.isFollowing
        // Goes to the voice at once instead of with the next paragraph.
        if (follow.isFollowing && state.isLiveReading) browser.highlightSpokenParagraph()
    }
    DisposableEffect(Unit) { onDispose { browser.holdPageScroll = false } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AndroidView(
            factory = { context ->
                FrameLayout(context).also { BrowserSession.attach(BrowserScreenKind.CAR, it, context.applicationContext, browser) }
            },
            update = {
                if (BrowserSession.shownOn == BrowserScreenKind.CAR) {
                    BrowserSession.currentWebView()?.let { page ->
                        page.keepAliveInBackground = true
                        page.isEnabled = true
                        page.visibility = android.view.View.VISIBLE
                    }
                }
            },
            onRelease = { BrowserSession.detach(BrowserScreenKind.CAR, it, browser) },
            modifier = Modifier.fillMaxSize().clipToBounds()
        )
        when {
            BrowserSession.shownOn == BrowserScreenKind.PHONE -> Covered {
                CarMessage(stringResource(R.string.car_open_on_phone), stringResource(R.string.car_show_here)) { BrowserSession.showOn(BrowserScreenKind.CAR, browser) }
            }
            state.flashHandleRed -> Covered {
                CarMessage(stringResource(R.string.car_page_no_text), stringResource(R.string.common_try_again)) { browser.startLiveReading() }
            }
            state.isLoading -> LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp)
            )
        }
        if (isShown && !follow.isFollowing && state.isLiveReading) {
            CarPill(stringResource(R.string.car_back_to_voice), { follow.follow() }, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
    }
}

@Composable
private fun Covered(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
