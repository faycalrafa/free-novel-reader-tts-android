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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.car.CarServices
import com.novelarrow.reader.playback.PlaybackProgress
import com.novelarrow.reader.playback.PlaybackSource
import com.novelarrow.reader.theme.hairlineBorder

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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(timerText(timerMinutes, timerSeconds), "Sleep timer", Icons.Outlined.Timer) { services.cycleSleepTimer() }
                ControlButton(Icons.Default.SkipPrevious, "Previous chapter") { services.previousChapter() }
                ControlButton(Icons.Default.FastRewind, "Previous paragraph") { services.previousParagraph() }
                PlayButton(progress.isPlaying) { services.togglePlayPause() }
                ControlButton(Icons.Default.FastForward, "Next paragraph") { services.nextParagraph() }
                ControlButton(Icons.Default.SkipNext, "Next chapter") { services.nextChapter() }
                TextButton(rateText(rate), "Speed") { services.cycleSpeed() }
            }
        }
    }
}

/** A tap jumps there; the touch area is much taller than the line. */
@Composable
private fun ProgressLine(progress: PlaybackProgress, onSeek: (Float) -> Unit) {
    val seek by rememberUpdatedState(onSeek)
    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics { contentDescription = "Progress" }
            .pointerInput(Unit) { detectTapGestures { seek(it.x / size.width) } },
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
            contentDescription = if (isPlaying) "Pause" else "Play",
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

private fun placeText(progress: PlaybackProgress): String = when (progress.source) {
    PlaybackSource.READER -> "Ch. ${progress.chapterIndex + 1} / ${progress.totalChapters}"
    PlaybackSource.BROWSER -> "Web page"
    PlaybackSource.AUDIO_FILE -> "Track ${progress.currentParagraphIndex + 1} / ${progress.totalParagraphs}"
    else -> ""
}

private fun paragraphText(progress: PlaybackProgress): String = when {
    progress.source == PlaybackSource.AUDIO_FILE -> "${clock(progress.audioFilePositionMs)} / ${clock(progress.audioFileDurationMs)}"
    progress.totalParagraphs <= 0 -> ""
    else -> "¶ ${progress.currentParagraphIndex + 1} / ${progress.totalParagraphs} (${(progressFraction(progress) * 100).toInt()}%)"
}

private fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)

private fun rateText(rate: Float): String = "${"%.2f".format(rate).trimEnd('0').trimEnd('.', ',')}x"

private fun timerText(minutes: Int, seconds: Int): String = when {
    minutes <= 0 -> "Off"
    seconds > 0 -> "%d:%02d".format(seconds / 60, seconds % 60)
    else -> "${minutes}m"
}
