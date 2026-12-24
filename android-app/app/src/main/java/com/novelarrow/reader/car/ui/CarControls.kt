package com.novelarrow.reader.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.R
import com.novelarrow.reader.car.CarServices
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.theme.hairlineBorder
import java.util.Locale

/** The same bar as under the phone reader, larger: progress, place, timer, chapter, paragraph, play, speed. */
@Composable
internal fun CarControls(services: CarServices, progress: PlaybackProgress) {
    val rate by services.speechRate.collectAsState()
    val timerMinutes by services.sleepTimerMinutes.collectAsState()
    val timerSeconds by services.sleepTimerSeconds.collectAsState()
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = hairlineBorder(),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp)) {
            ProgressLine(progress) { services.seekToFraction(it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(placeText(progress), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text(paragraphText(progress), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            // Player buttons are in the same order in every language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(timerText(timerMinutes, timerSeconds), stringResource(R.string.reader_sleep_timer), Icons.Outlined.Timer) { services.cycleSleepTimer() }
                    ControlButton(Icons.Default.SkipPrevious, stringResource(R.string.model_button_previous_chapter)) { services.previousChapter() }
                    ControlButton(Icons.Default.FastRewind, stringResource(R.string.model_button_previous_paragraph)) { services.previousParagraph() }
                    PlayButton(progress.isPlaying) { services.togglePlayPause() }
                    ControlButton(Icons.Default.FastForward, stringResource(R.string.model_button_next_paragraph)) { services.nextParagraph() }
                    ControlButton(Icons.Default.SkipNext, stringResource(R.string.model_button_next_chapter)) { services.nextChapter() }
                    TextButton(rateText(rate), stringResource(R.string.car_speed)) { services.cycleSpeed() }
                }
            }
        }
    }
}

/** A tap jumps there; the touch area is much taller than the line. */
@Composable
private fun ProgressLine(progress: PlaybackProgress, onSeek: (Float) -> Unit) {
    val seek by rememberUpdatedState(onSeek)
    val label = stringResource(R.string.car_progress)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics { contentDescription = label }
            .pointerInput(isRtl) { detectTapGestures { seek(if (isRtl) 1f - it.x / size.width else it.x / size.width) } },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer))
        Box(Modifier.fillMaxWidth(progressFraction(progress)).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun ControlButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(76.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(38.dp))
    }
}

@Composable
private fun PlayButton(isPlaying: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = stringResource(if (isPlaying) R.string.common_pause else R.string.common_play),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(42.dp)
        )
    }
}

@Composable
private fun TextButton(text: String, label: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Box(Modifier.height(76.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .height(52.dp)
                .widthIn(min = 104.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 14.dp)
                .semantics { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxHeight().size(24.dp))
            Text(text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

internal fun progressFraction(progress: PlaybackProgress): Float = when {
    progress.source == PlaybackSource.AUDIO_FILE ->
        if (progress.audioFileDurationMs <= 0) 0f else progress.audioFilePositionMs.toFloat() / progress.audioFileDurationMs
    progress.totalParagraphs <= 0 -> 0f
    else -> (progress.currentParagraphIndex + 1f) / progress.totalParagraphs
}.coerceIn(0f, 1f)

@Composable
private fun placeText(progress: PlaybackProgress): String = when (progress.source) {
    PlaybackSource.READER -> stringResource(R.string.reader_chapter_short, progress.chapterIndex + 1, progress.totalChapters)
    PlaybackSource.BROWSER -> stringResource(R.string.car_web_page)
    PlaybackSource.AUDIO_FILE -> stringResource(R.string.car_track, progress.currentParagraphIndex + 1, progress.totalParagraphs)
    else -> ""
}

@Composable
private fun paragraphText(progress: PlaybackProgress): String = when {
    progress.source == PlaybackSource.AUDIO_FILE -> "${clock(progress.audioFilePositionMs)} / ${clock(progress.audioFileDurationMs)}"
    progress.totalParagraphs <= 0 -> ""
    else -> stringResource(
        R.string.car_paragraph, progress.currentParagraphIndex + 1, progress.totalParagraphs, (progressFraction(progress) * 100).toInt()
    )
}

private fun clock(ms: Long): String = "%d:%02d".format(Locale.US, ms / 60_000, ms / 1_000 % 60)

@Composable
private fun rateText(rate: Float): String = stringResource(R.string.common_speed, "%.2f".format(Locale.US, rate).trimEnd('0').trimEnd('.'))

@Composable
private fun timerText(minutes: Int, seconds: Int): String = when {
    minutes <= 0 -> stringResource(R.string.reader_off)
    seconds > 0 -> "%d:%02d".format(Locale.US, seconds / 60, seconds % 60)
    else -> stringResource(R.string.reader_minutes_short, minutes)
}
