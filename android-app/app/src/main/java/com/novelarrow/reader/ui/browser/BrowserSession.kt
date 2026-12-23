package com.novelarrow.reader.ui.browser

import android.app.Application
import android.content.Context
import android.content.MutableContextWrapper
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.annotation.MainThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The two places that can show the browser. */
enum class BrowserScreenKind { PHONE, CAR }

/**
 * The one browser of the process: one [BrowserViewModel] and one [WebView], shared by the phone and the
 * car, so a tab is never loaded twice. The page moves to whichever screen shows it. Everything is thrown
 * away when neither the phone activity nor a car uses it any more, as it was with an activity alone.
 */
@MainThread
object BrowserSession : ViewModelStoreOwner {

    private const val TAG = "BrowserSession"

    override var viewModelStore = ViewModelStore()
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val users = mutableSetOf<Any>()
    private var webView: BackgroundAwareWebView? = null
    private var webContext: MutableContextWrapper? = null
    private var actions: Job? = null
    private val containers = mutableMapOf<BrowserScreenKind, Pair<FrameLayout, Context>>()

    /** The screen that has the page now, null when none shows it. */
    var shownOn by mutableStateOf<BrowserScreenKind?>(null)
        private set

    fun viewModel(application: Application): BrowserViewModel =
        ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(application))[BrowserViewModel::class.java]

    /** [user] is an activity or a car session. */
    fun retain(user: Any) {
        users += user
    }

    /** @param isRecreated the activity comes back at once, for example after a rotation */
    fun release(user: Any, isRecreated: Boolean = false) {
        users -= user
        if (users.isNotEmpty() || isRecreated) return
        containers.clear()
        destroyWebView()
        viewModelStore.clear()
        viewModelStore = ViewModelStore()
        AppLogger.i(TAG, "Browser closed, no screen uses it")
    }

    /** Offers [container] as a place for the page. The car gets it at once, the phone only if no car has it. */
    fun attach(kind: BrowserScreenKind, container: FrameLayout, context: Context, viewModel: BrowserViewModel) {
        containers[kind] = container to context
        if (kind == BrowserScreenKind.CAR || shownOn != BrowserScreenKind.CAR) moveTo(kind, viewModel)
    }

    /** The user asked for the page on [kind]. */
    fun showOn(kind: BrowserScreenKind, viewModel: BrowserViewModel) = moveTo(kind, viewModel)

    fun detach(kind: BrowserScreenKind, container: FrameLayout, viewModel: BrowserViewModel) {
        if (containers[kind]?.first !== container) return
        containers -= kind
        if (shownOn != kind) return
        val other = containers.keys.firstOrNull()
        when {
            other != null -> moveTo(other, viewModel)
            // The car takes its screen away whenever another app is shown. The page has to live on, because
            // it finds and loads the next chapter while the user looks at the map.
            kind == BrowserScreenKind.CAR && users.isNotEmpty() -> {
                container.removeAllViews()
                shownOn = null
                AppLogger.i(TAG, "Page kept without a screen")
            }
            else -> destroyWebView()
        }
    }

    fun currentWebView(): BackgroundAwareWebView? = webView

    private fun moveTo(kind: BrowserScreenKind, viewModel: BrowserViewModel) {
        val (container, context) = containers[kind] ?: return
        val page = webView ?: createWebView(context, viewModel)
        if (page.parent === container) return
        (page.parent as? ViewGroup)?.removeView(page)
        // Page menus need the activity on the phone; the car window has none.
        webContext?.baseContext = context
        container.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        shownOn = kind
        AppLogger.i(TAG, "Page shown on $kind")
    }

    private fun createWebView(context: Context, viewModel: BrowserViewModel): BackgroundAwareWebView {
        val wrapper = MutableContextWrapper(context)
        val page = createConfiguredWebView(wrapper, viewModel)
        webContext = wrapper
        webView = page
        viewModel.onWebViewCreated()
        page.loadUrl(viewModel.uiState.value.currentUrl)
        actions = scope.launch {
            viewModel.browserActions.collect { run(page, it) }
        }
        return page
    }

    private fun run(page: WebView, action: BrowserAction) {
        when (action) {
            is BrowserAction.LoadUrl -> page.loadUrl(action.url)
            is BrowserAction.LoadDataWithBaseUrl ->
                page.loadDataWithBaseURL(action.baseUrl, action.data, action.mimeType, action.encoding, action.historyUrl)
            is BrowserAction.GoBack -> if (page.canGoBack()) page.goBack()
            is BrowserAction.GoForward -> if (page.canGoForward()) page.goForward()
            is BrowserAction.Reload -> page.reload()
            is BrowserAction.EvaluateJavascript -> page.evaluateJavascript(action.script, action.callback)
        }
    }

    private fun destroyWebView() {
        actions?.cancel()
        actions = null
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.loadUrl("about:blank")
            it.destroy()
        }
        webView = null
        webContext = null
        shownOn = null
    }
}
