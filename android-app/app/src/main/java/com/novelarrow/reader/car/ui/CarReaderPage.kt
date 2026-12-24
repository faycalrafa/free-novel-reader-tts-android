package com.novelarrow.reader.car.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.car.CarInput
import com.novelarrow.reader.car.CarNavigator
import com.novelarrow.reader.car.CarPage
import com.novelarrow.reader.car.CarServices
import com.novelarrow.reader.car.FollowController
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.ParagraphDirection
import com.novelarrow.reader.theme.forParagraph
import com.novelarrow.reader.ui.reader.HIGHLIGHT_MS
import com.novelarrow.reader.ui.reader.paragraphHighlight
import kotlinx.coroutines.delay

/** How far down the page the spoken paragraph starts; what was read before stays visible above it. */
private const val SPOKEN_AT = 0.28f

/** The chapter the player holds, as on the phone: it follows the voice, scrolls freely, and a tap reads from there. */
@Composable
internal fun CarReaderPage(services: CarServices, navigator: CarNavigator, progress: PlaybackProgress, input: CarInput) {
    val paragraphs by services.paragraphs.collectAsState()
    when {
        progress.source == PlaybackSource.AUDIO_FILE -> CarMessage(progress.chapterTitle, stringResource(R.string.car_more_audio)) { navigator.open(CarPage.Audio) }
        progress.source == PlaybackSource.NONE || paragraphs.isEmpty() ->
            CarMessage(stringResource(R.string.car_nothing_to_read), stringResource(R.string.car_open_library)) { navigator.open(CarPage.Library) }
        // A new chapter starts a new list, so nothing scrolls through the old one's length.
        else -> key(progress.chapterId, progress.chapterTitle) { Chapter(services, paragraphs, progress, input) }
    }
}

@Composable
private fun Chapter(services: CarServices, paragraphs: List<Paragraph>, progress: PlaybackProgress, input: CarInput) {
    val settings by services.settings.collectAsState()
    val current = progress.currentParagraphIndex.coerceIn(paragraphs.indices)
    val list = remember { LazyListState((current - 1).coerceAtLeast(0)) }
    val follow = remember { FollowController(SystemClock::uptimeMillis) }
    val isPlaying by rememberUpdatedState(progress.isPlaying)

    ScrollTarget(input, list) { dy ->
        follow.onScrolledByHand()
        list.dispatchRawDelta(dy)
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            follow.check(isPlaying)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val offset = -(constraints.maxHeight * SPOKEN_AT).toInt()
        LaunchedEffect(current, follow.isFollowing, settings.carTextSizeSp) {
            if (follow.isFollowing) list.animateScrollToItem(current, offset)
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            itemsIndexed(paragraphs, key = { index, _ -> index }) { index, paragraph ->
                ParagraphRow(paragraph, index == current, settings.carTextSizeSp) {
                    follow.follow()
                    services.readFrom(index)
                }
            }
            // Lets the last paragraph reach the reading position too.
            item { Box(Modifier.fillParentMaxHeight(1f - SPOKEN_AT)) }
        }
        if (!follow.isFollowing) {
            CarPill(stringResource(R.string.car_back_to_voice), { follow.follow() }, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
    }
}

@Composable
private fun ParagraphRow(paragraph: Paragraph, isCurrent: Boolean, sizeSp: Float, onClick: () -> Unit) {
    val tokens = LocalAppTokens.current
    val highlight = animateColorAsState(
        if (isCurrent) tokens.readerHighlight else tokens.readerHighlight.copy(alpha = 0f), tween(HIGHLIGHT_MS), label = "highlight"
    )
    val marker = animateFloatAsState(if (isCurrent) 1f else 0f, tween(HIGHLIGHT_MS), label = "marker")
    val size = if (paragraph.isHeading) sizeSp + 4 else sizeSp
    val text = paragraph.spokenText.ifBlank { paragraph.rawText }
    ParagraphDirection(text) {
        Text(
            text = text,
            style = LocalTextStyle.current.copy(
                fontSize = size.sp,
                lineHeight = (size * 1.5f).sp,
                fontWeight = if (paragraph.isHeading) FontWeight.SemiBold else FontWeight.Normal
            ).forParagraph(text, paragraph.isHeading),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(MaterialTheme.shapes.small)
                .paragraphHighlight(highlight, marker, tokens.readerHighlightBar)
                .clickable(onClick = onClick)
                .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
        )
    }
}
