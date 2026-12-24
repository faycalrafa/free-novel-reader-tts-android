package com.novelarrow.reader.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Timeline
import com.novelarrow.reader.R
import com.novelarrow.reader.util.AppText
import java.util.Locale

internal data class ParagraphQueueEntry(
    val paragraphIndex: Int,
    val mediaId: String,
    val mediaItem: MediaItem
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class AutoParagraphWindowTimeline(
    val entries: List<ParagraphQueueEntry>,
    val activeWindowIndex: Int,
    private val durationMs: Long
) : Timeline() {

    private val durationUs: Long = if (durationMs > 0L) durationMs * 1000L else C.TIME_UNSET

    override fun getWindowCount(): Int = entries.size

    override fun getPeriodCount(): Int = entries.size

    override fun getWindow(
        windowIndex: Int,
        window: Window,
        defaultPositionProjectionUs: Long
    ): Window {
        val entry = entries[windowIndex]
        return window.set(
            entry.mediaId,
            entry.mediaItem,
            /* manifest = */ null,
            /* presentationStartTimeMs = */ C.TIME_UNSET,
            /* windowStartTimeMs = */ C.TIME_UNSET,
            /* elapsedRealtimeEpochOffsetMs = */ C.TIME_UNSET,
            /* isSeekable = */ true,
            /* isDynamic = */ false,
            /* liveConfiguration = */ null,
            /* defaultPositionUs = */ 0L,
            /* durationUs = */ durationUs,
            /* firstPeriodIndex = */ windowIndex,
            /* lastPeriodIndex = */ windowIndex,
            /* positionInFirstPeriodUs = */ 0L
        )
    }

    override fun getPeriod(
        periodIndex: Int,
        period: Period,
        setIds: Boolean
    ): Period {
        val entry = entries[periodIndex]
        val id = if (setIds) entry.mediaId else null
        val uid = if (setIds) entry.mediaId else null
        return period.set(id, uid, periodIndex, durationUs, 0L)
    }

    override fun getIndexOfPeriod(uid: Any): Int {
        return entries.indexOfFirst { it.mediaId == uid }
    }

    override fun getUidOfPeriod(periodIndex: Int): Any {
        return entries[periodIndex].mediaId
    }

    fun paragraphIndexForWindow(windowIndex: Int): Int? =
        entries.getOrNull(windowIndex)?.paragraphIndex

    companion object {
        private const val PREVIEW_MAX_LEN = 90
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun build(
            chapterTitle: String,
            novelTitle: String,
            currentParagraphIndex: Int,
            totalParagraphs: Int,
            previousText: String,
            currentText: String,
            nextText: String,
            speechRate: Float,
            currentMediaMetadata: MediaMetadata,
            durationMs: Long
        ): AutoParagraphWindowTimeline? {
            if (totalParagraphs <= 0 || currentText.isBlank()) return null

            val entries = mutableListOf<ParagraphQueueEntry>()
            val album = novelTitle.ifBlank { chapterTitle }

            if (currentParagraphIndex > 0 && previousText.isNotBlank()) {
                val prevIdx = currentParagraphIndex - 1
                val prevId = "para_$prevIdx"
                val prevMeta = MediaMetadata.Builder()
                    .setTitle("↑ ${truncate(previousText, PREVIEW_MAX_LEN)}")
                    .setSubtitle(AppText.get(R.string.playback_previous_paragraph, currentParagraphIndex, totalParagraphs))
                    .setAlbumTitle(album)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
                    .build()
                val prevItem = MediaItem.Builder()
                    .setMediaId(prevId)
                    .setMediaMetadata(prevMeta)
                    .build()
                entries.add(ParagraphQueueEntry(prevIdx, prevId, prevItem))
            }

            val activeIdx = entries.size
            val curId = "para_$currentParagraphIndex"
            val curItem = MediaItem.Builder()
                .setMediaId(curId)
                .setMediaMetadata(currentMediaMetadata)
                .build()
            entries.add(ParagraphQueueEntry(currentParagraphIndex, curId, curItem))

            if (currentParagraphIndex + 1 < totalParagraphs && nextText.isNotBlank()) {
                val nextIdx = currentParagraphIndex + 1
                val nextId = "para_$nextIdx"
                val nextMeta = MediaMetadata.Builder()
                    .setTitle("↓ ${truncate(nextText, PREVIEW_MAX_LEN)}")
                    .setSubtitle(AppText.get(R.string.playback_next_paragraph, currentParagraphIndex + 2, totalParagraphs))
                    .setAlbumTitle(album)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
                    .build()
                val nextItem = MediaItem.Builder()
                    .setMediaId(nextId)
                    .setMediaMetadata(nextMeta)
                    .build()
                entries.add(ParagraphQueueEntry(nextIdx, nextId, nextItem))
            }

            return AutoParagraphWindowTimeline(
                entries = entries,
                activeWindowIndex = activeIdx,
                durationMs = durationMs
            )
        }

        fun formatSpeedLabel(rate: Float): String {
            val formatted = String.format(Locale.US, "%.2f", rate)
                .trimEnd('0')
                .let { if (it.endsWith('.')) "${it}0" else it }
            return AppText.get(R.string.common_speed, formatted)
        }

        private fun truncate(text: String, maxLen: Int): String {
            val normalized = text.replace(WHITESPACE_REGEX, " ").trim()
            return if (normalized.length > maxLen) {
                normalized.substring(0, maxLen).trimEnd() + "…"
            } else {
                normalized
            }
        }
    }
}
