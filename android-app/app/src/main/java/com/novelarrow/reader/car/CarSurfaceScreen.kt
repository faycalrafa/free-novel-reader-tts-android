package com.novelarrow.reader.car

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.novelarrow.reader.R
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import com.novelarrow.reader.theme.BookReaderTheme
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * The template around the car surface. NavigationTemplate is the one that leaves the surface free;
 * without a routing card only the two strips cover it, and [Action.PAN] makes the host send drags.
 */
class CarSurfaceScreen(carContext: CarContext) : Screen(carContext) {

    init {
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
        // Does nothing when the app is already running; needed when only the car started the process.
        AudioPlaybackCoordinator.initialize(carContext.applicationContext)
        AudioPlaybackCoordinator.togglePlayPause()
    }
}

// Prototype pages: they prove that Compose and a WebView draw, scroll and take taps on the car
// surface. The car shell replaces everything below.

private const val PAGE_TAG = "CarPage"
private const val ARTICLE_URL = "https://en.wikipedia.org/wiki/Novel"
private const val PARAGRAPH_COUNT = 200

/** Page and place of the prototype; outlives the car window. */
class CarPrototypeState {
    internal val listState = LazyListState()
    internal var webTab by mutableStateOf(false)
    internal var tapped by mutableIntStateOf(-1)
}

@Composable
internal fun CarPrototype(state: CarPrototypeState, areas: CarAreas, input: CarInput) = BookReaderTheme {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(areas.stable)) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrototypeButton("List") { state.webTab = false }
            PrototypeButton("Web page") { state.webTab = true }
            PrototypeButton("Auto scroll", input::toggleAutoScroll)
            SecondsShown()
        }
        if (state.webTab) WebTab(input) else ListTab(state, input)
    }
}

@Composable
private fun PrototypeButton(label: String, onClick: () -> Unit) {
    Button(onClick = {
        AppLogger.i(PAGE_TAG, "button: $label")
        onClick()
    }) { Text(label, fontSize = 20.sp) }
}

/** Changes every second, so a still page keeps asking for frames and a stopped screen is visible. */
@Composable
private fun SecondsShown() {
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            seconds++
        }
    }
    Text("$seconds s", color = MaterialTheme.colorScheme.onBackground, fontSize = 20.sp)
}

@Composable
private fun ListTab(state: CarPrototypeState, input: CarInput) {
    ScrollTarget(input, state.listState) { _, dy -> state.listState.dispatchRawDelta(dy) }
    LazyColumn(state = state.listState, modifier = Modifier.fillMaxSize()) {
        items(PARAGRAPH_COUNT) { index ->
            Text(
                text = "Paragraph ${index + 1}. " + SAMPLE_TEXT,
                fontSize = 24.sp,
                lineHeight = 36.sp,
                color = if (state.tapped == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        AppLogger.i(PAGE_TAG, "paragraph ${index + 1} tapped")
                        state.tapped = index
                    }
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun WebTab(input: CarInput) {
    // Counts up when the page's process dies, which makes a new WebView.
    var generation by remember { mutableIntStateOf(0) }
    key(generation) {
        var page by remember { mutableStateOf<CarWebView?>(null) }
        page?.let { web -> ScrollTarget(input, web) { _, dy -> web.scrollWithin(dy) } }
        AndroidView(
            factory = { context -> CarWebView(context) { generation++ }.also { page = it } },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize().clipToBounds()
        )
    }
}

@Composable
private fun ScrollTarget(input: CarInput, key: Any, scroll: (Float, Float) -> Float) {
    DisposableEffect(input, key) {
        val target = object : CarScrollTarget {
            override fun scrollBy(dx: Float, dy: Float) = scroll(dx, dy)
        }
        input.target = target
        onDispose { if (input.target === target) input.target = null }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
private class CarWebView(context: Context, onRendererGone: () -> Unit) : WebView(context) {

    private var pending = 0f

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = LoggingClient(onRendererGone)
        AppLogger.i(PAGE_TAG, "WebView created, loading $ARTICLE_URL")
        loadUrl(ARTICLE_URL)
    }

    /** Whole pixels only, kept inside the page; the fraction waits for the next step. */
    fun scrollWithin(dy: Float): Float {
        pending += dy
        val whole = pending.toInt()
        pending -= whole
        val end = (computeVerticalScrollRange() - computeVerticalScrollExtent()).coerceAtLeast(0)
        val to = (scrollY + whole).coerceIn(0, end)
        val moved = to - scrollY
        scrollTo(scrollX, to)
        return if (moved == whole) dy else moved.toFloat()
    }
}

private class LoggingClient(private val onRendererGone: () -> Unit) : WebViewClient() {
    override fun onPageFinished(view: WebView, url: String) {
        AppLogger.i(PAGE_TAG, "WebView page finished: $url, view ${view.width}x${view.height}, content height ${view.contentHeight}")
    }

    override fun onPageCommitVisible(view: WebView, url: String) = AppLogger.i(PAGE_TAG, "WebView page visible: $url")

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) AppLogger.w(PAGE_TAG, "WebView error ${error.errorCode} ${error.description}: ${request.url}")
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        AppLogger.e(PAGE_TAG, "WebView process gone, crashed ${detail.didCrash()}")
        onRendererGone()
        return true
    }
}

private const val SAMPLE_TEXT =
    "The road ran on between the hills, and the voice kept reading while the evening came down over the " +
        "fields. Nobody in the car spoke for a long time. Each village passed with its few lit windows, a dog " +
        "at a gate, a sign too dark to read, and then the hedges closed in again. It was the kind of chapter " +
        "that asks for patience, long and slow, and it fitted the drive so well that no one thought of " +
        "turning it off before the last page."
