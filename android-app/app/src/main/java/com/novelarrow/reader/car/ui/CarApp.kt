package com.novelarrow.reader.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.car.CarAreas
import com.novelarrow.reader.car.CarInput
import com.novelarrow.reader.car.CarNavigator
import com.novelarrow.reader.car.CarPage
import com.novelarrow.reader.car.CarScrollTarget
import com.novelarrow.reader.car.CarServices
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.theme.BookReaderTheme
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.panelEdge

/**
 * Every page is laid out this many units high, whatever the car screen, so controls keep the same share
 * of a small phone preview and of a large car display.
 */
internal const val PAGE_HEIGHT_UNITS = 520f

/** All pages of the car screen: a top bar, the page, and the player controls that are always there. */
@Composable
internal fun CarApp(services: CarServices, navigator: CarNavigator, areas: CarAreas, input: CarInput) {
    val settings by services.settings.collectAsState()
    val progress by services.progress.collectAsState()
    BookReaderTheme(settings.theme) {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(areas.stable)) {
            CompositionLocalProvider(LocalDensity provides Density(constraints.maxHeight / PAGE_HEIGHT_UNITS)) {
                Column(Modifier.fillMaxSize()) {
                    TopBar(services, navigator, progress)
                    Pages(services, navigator, progress, input, Modifier.weight(1f).fillMaxWidth())
                    CarControls(services, progress)
                }
            }
        }
    }
}

@Composable
private fun Pages(services: CarServices, navigator: CarNavigator, progress: PlaybackProgress, input: CarInput, modifier: Modifier) {
    val page = navigator.current
    // Stays in place behind the other pages, because reading a web page needs it to go on.
    var webOpened by remember { mutableStateOf(false) }
    if (page == CarPage.Web) webOpened = true
    Box(modifier) {
        if (webOpened) {
            val isShown = page == CarPage.Web
            Box(Modifier.fillMaxSize().alpha(if (isShown) 1f else 0f)) { CarWebPage(services, progress, input, isShown) }
        }
        when (page) {
            CarPage.Reader -> CarReaderPage(services, navigator, progress, input)
            CarPage.Menu -> CarMenuPage(services, navigator, progress, input)
            CarPage.Library -> CarLibraryPage(services, navigator, progress, input)
            is CarPage.Chapters -> CarChaptersPage(services, navigator, page, progress, input)
            CarPage.Audio -> CarAudioPage(services, navigator, input)
            CarPage.Tabs -> CarTabsPage(services, navigator, input)
            CarPage.Web -> Unit
        }
    }
}

@Composable
private fun TopBar(services: CarServices, navigator: CarNavigator, progress: PlaybackProgress) {
    Row(
        Modifier.fillMaxWidth().height(68.dp).background(MaterialTheme.colorScheme.surface).panelEdge().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (navigator.canGoBack) {
            BarButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.common_back)) { navigator.back() }
        } else {
            BarButton(Icons.Outlined.Menu, stringResource(R.string.car_menu)) { navigator.open(CarPage.Menu) }
        }
        Text(
            text = barTitle(navigator.current, progress),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Beside the button also when the title is written in the other direction.
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp).wrapContentWidth(Alignment.Start)
        )
        val novelId = progress.novelId
        if (progress.source == PlaybackSource.READER && novelId != null) {
            BarButton(Icons.AutoMirrored.Outlined.FormatListBulleted, stringResource(R.string.car_chapters)) {
                navigator.open(CarPage.Chapters(novelId, progress.novelTitle))
            }
        }
        BarButton(Icons.Outlined.Language, stringResource(R.string.car_tabs)) { navigator.open(CarPage.Tabs) }
        BarButton(Icons.Outlined.FormatSize, stringResource(R.string.car_text_size)) { services.cycleTextSize() }
        Spacer(Modifier.size(2.dp))
    }
}

@Composable
private fun barTitle(page: CarPage, progress: PlaybackProgress): String = when (page) {
    CarPage.Menu -> "BookReader"
    CarPage.Library -> stringResource(R.string.reader_library)
    is CarPage.Chapters -> page.title
    CarPage.Audio -> stringResource(R.string.reader_audio_studio)
    CarPage.Tabs -> stringResource(R.string.car_tabs)
    CarPage.Web -> progress.chapterTitle.takeIf { progress.source == PlaybackSource.BROWSER } ?: stringResource(R.string.car_browser)
    CarPage.Reader -> when (progress.source) {
        PlaybackSource.NONE -> "BookReader"
        PlaybackSource.READER ->
            stringResource(R.string.car_chapter_and_novel, shortChapterTitle(progress.novelTitle, progress.chapterTitle), progress.novelTitle)
        else -> progress.chapterTitle
    }
}

/** Chapter files are often named after the novel; without it the chapter number fits on the screen. */
internal fun shortChapterTitle(novel: String, chapter: String): String {
    if (novel.isBlank() || !chapter.startsWith(novel, ignoreCase = true)) return chapter
    return chapter.drop(novel.length).trimStart(' ', '-', '–', '_', ':', '·').ifBlank { chapter }
}

@Composable
internal fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(64.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(30.dp))
    }
}

/** One sentence and, if there is something to do about it, one button. */
@Composable
internal fun CarMessage(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text, style = LocalTextStyle.current.copy(textDirection = TextDirection.Content), fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) CarPill(action, onAction)
    }
}

@Composable
internal fun CarPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .border(1.dp, LocalAppTokens.current.hairline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 19.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1)
    }
}

/** Sends the host's drags and flings to [scroll] while [enabled]. */
@Composable
internal fun ScrollTarget(input: CarInput, key: Any, enabled: Boolean = true, scroll: (Float) -> Float) {
    DisposableEffect(input, key, enabled) {
        val target = object : CarScrollTarget {
            override fun scrollBy(dx: Float, dy: Float) = scroll(dy)
        }
        if (enabled) input.target = target
        onDispose { if (input.target === target) input.target = null }
    }
}
