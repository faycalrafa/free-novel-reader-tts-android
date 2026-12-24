package com.novelarrow.reader.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.car.CarInput
import com.novelarrow.reader.car.CarNavigator
import com.novelarrow.reader.car.CarPage
import com.novelarrow.reader.car.CarServices
import com.novelarrow.reader.car.ChapterJump
import com.novelarrow.reader.car.ChapterRange
import com.novelarrow.reader.data.export.AudioFileItem
import com.novelarrow.reader.data.export.AudioLibraryContent
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.playback.PlaybackSource
import kotlinx.coroutines.launch

@Composable
internal fun CarMenuPage(services: CarServices, navigator: CarNavigator, progress: PlaybackProgress, input: CarInput) {
    CarList(input) {
        item {
            val title = if (progress.source == PlaybackSource.READER) progress.novelTitle else progress.chapterTitle
            val nothing = stringResource(R.string.playback_no_chapter)
            CarRow(stringResource(R.string.car_continue), if (progress.source == PlaybackSource.NONE) title.ifBlank { nothing } else title, Icons.Outlined.PlayArrow) {
                if (!progress.isPlaying) services.togglePlayPause()
                navigator.open(if (progress.source == PlaybackSource.BROWSER) CarPage.Web else CarPage.Reader)
            }
        }
        item { CarRow(stringResource(R.string.reader_library), stringResource(R.string.car_library_note), Icons.AutoMirrored.Outlined.MenuBook) { navigator.open(CarPage.Library) } }
        item { CarRow(stringResource(R.string.car_tabs), stringResource(R.string.car_tabs_note), Icons.Outlined.Language) { navigator.open(CarPage.Tabs) } }
        item { CarRow(stringResource(R.string.reader_audio_studio), stringResource(R.string.car_audio_note), Icons.Outlined.Headphones) { navigator.open(CarPage.Audio) } }
    }
}

@Composable
internal fun CarLibraryPage(services: CarServices, navigator: CarNavigator, progress: PlaybackProgress, input: CarInput) {
    val novels by produceState<List<Novel>?>(null) { value = services.novels() }
    val shown = novels ?: return CarMessage(stringResource(R.string.car_loading_library))
    if (shown.isEmpty()) return CarMessage(stringResource(R.string.car_library_empty))
    CarList(input) {
        itemsIndexed(shown, key = { _, novel -> novel.id }) { _, novel ->
            CarRow(
                title = novel.title,
                subtitle = stringResource(R.string.reader_chapter_short, novel.currentChapterIndex + 1, novel.chapterCount),
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                isCurrent = novel.id == progress.novelId,
                trailing = { CarPill(stringResource(R.string.car_chapters), { navigator.open(CarPage.Chapters(novel.id, novel.title)) }) }
            ) {
                services.playNovel(novel.id)
                navigator.showReader()
            }
        }
    }
}

@Composable
internal fun CarChaptersPage(
    services: CarServices, navigator: CarNavigator, page: CarPage.Chapters, progress: PlaybackProgress, input: CarInput
) {
    val chapters by produceState<List<Chapter>?>(null, page.novelId) { value = services.chapters(page.novelId) }
    val shown = chapters ?: return CarMessage(stringResource(R.string.car_loading_chapters))
    if (shown.isEmpty()) return CarMessage(stringResource(R.string.car_no_chapters))
    val current = if (page.novelId == progress.novelId) progress.chapterIndex.coerceIn(shown.indices) else -1
    val list = remember(page.novelId) { LazyListState((current - 1).coerceAtLeast(0)) }
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxSize()) {
        JumpRail(ChapterRange(0, shown.lastIndex)) { scope.launch { list.scrollToItem(it) } }
        CarList(input, list) {
            itemsIndexed(shown, key = { _, chapter -> chapter.id }) { index, chapter ->
                CarRow(
                    title = shortChapterTitle(page.title, chapter.displayTitle),
                    subtitle = null,
                    number = index + 1,
                    isCurrent = index == current,
                    isMuted = chapter.isCompleted,
                    trailing = { if (chapter.isCompleted) DoneMark() }
                ) {
                    services.playNovel(page.novelId, chapter.id)
                    navigator.showReader()
                }
            }
        }
    }
}

/** Each tap goes to a part of the novel and splits that part again, down to what the list shows. */
@Composable
private fun JumpRail(all: ChapterRange, onJump: (Int) -> Unit) {
    var shown by remember(all) { mutableStateOf(all) }
    val parts = ChapterJump.split(shown)
    if (parts.isEmpty() && shown == all) return
    Column(Modifier.width(132.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface).padding(4.dp)) {
        if (shown != all) RailButton(stringResource(R.string.car_all), Modifier.weight(1f)) { shown = all }
        parts.forEach { part ->
            RailButton("${part.first + 1}", Modifier.weight(1f)) {
                onJump(part.first)
                if (ChapterJump.split(part).isNotEmpty()) shown = part
            }
        }
    }
}

@Composable
private fun RailButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { Text(label, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable
internal fun CarAudioPage(services: CarServices, navigator: CarNavigator, input: CarInput) {
    val content by produceState<AudioLibraryContent?>(null) { value = services.audio() }
    val shown = content ?: return CarMessage(stringResource(R.string.car_loading_audio))
    if (shown.isEmpty) return CarMessage(stringResource(R.string.car_no_audio))
    fun play(files: List<AudioFileItem>, index: Int) {
        services.playAudio(files, index)
        navigator.showReader()
    }
    CarList(input) {
        shown.folders.forEach { folder ->
            item(key = folder.folder.path) {
                CarRow(folder.name, pluralStringResource(R.plurals.car_files, folder.fileCount, folder.fileCount), Icons.Outlined.Folder) { if (folder.files.isNotEmpty()) play(folder.files, 0) }
            }
            itemsIndexed(folder.files, key = { _, file -> file.file.path }) { index, file ->
                CarRow(file.name, file.formattedSize, number = index + 1) { play(folder.files, index) }
            }
        }
        itemsIndexed(shown.standaloneFiles, key = { _, file -> file.file.path }) { index, file ->
            CarRow(file.name, file.formattedSize, Icons.Outlined.Headphones) { play(shown.standaloneFiles, index) }
        }
    }
}

@Composable
internal fun CarTabsPage(services: CarServices, navigator: CarNavigator, input: CarInput) {
    val state by services.browser.uiState.collectAsState()
    // The tab used last comes first.
    val tabs = state.tabs.sortedByDescending { it.id == state.currentTabId }
    CarList(input) {
        itemsIndexed(tabs, key = { _, tab -> tab.id }) { _, tab ->
            CarRow(tab.title.ifBlank { tab.url }, siteOf(tab.url), Icons.Outlined.Language, isCurrent = tab.id == state.currentTabId) {
                navigator.open(CarPage.Web)
                services.browser.openForReading(tab.id)
            }
        }
    }
}

internal fun siteOf(url: String): String = url.substringAfter("://").substringBefore('/').removePrefix("www.")

@Composable
private fun CarList(input: CarInput, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) {
    ScrollTarget(input, state) { state.dispatchRawDelta(it) }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), content = content)
}

@Composable
private fun DoneMark() = Icon(
    Icons.Outlined.Check, contentDescription = stringResource(R.string.reader_chapter_read), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp)
)

@Composable
private fun CarRow(
    title: String,
    subtitle: String?,
    icon: ImageVector? = null,
    number: Int? = null,
    isCurrent: Boolean = false,
    isMuted: Boolean = false,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    // Titles of the user keep their own direction.
    val style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (isCurrent) scheme.secondaryContainer else scheme.background)
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp).size(30.dp))
        if (number != null) Text("$number", fontSize = 18.sp, color = scheme.onSurfaceVariant, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, style = style, fontSize = 21.sp, fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isMuted && !isCurrent) scheme.onSurfaceVariant else scheme.onBackground,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = style, fontSize = 17.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}
