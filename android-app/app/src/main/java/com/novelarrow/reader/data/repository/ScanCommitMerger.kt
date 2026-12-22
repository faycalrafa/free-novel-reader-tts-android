package com.novelarrow.reader.data.repository

import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel

/**
 * Merges the result of a lock-free disk scan into the library as it is when the scan commits,
 * so reading progress made while the scan was running is never overwritten by its old snapshot.
 */
internal object ScanCommitMerger {

    /**
     * @param snapshotLastUpdated `lastUpdated` of the novel when the scan read it, null if it was not stored then
     * @param fresh the stored novel at commit time, null if it is not in the library
     */
    fun merge(
        scanned: Novel,
        scannedChapters: List<Chapter>,
        snapshotLastUpdated: Long?,
        fresh: Novel?,
        freshChapters: List<Chapter>
    ): Pair<Novel, List<Chapter>> {
        if (fresh == null) return Pair(scanned, scannedChapters)

        val progressMadeDuringScan = snapshotLastUpdated == null || fresh.lastUpdated > snapshotLastUpdated
        val chapters = if (progressMadeDuringScan) {
            val freshById = freshChapters.associateBy { it.id }
            scannedChapters.map { chapter ->
                val stored = freshById[chapter.id] ?: return@map chapter
                chapter.copy(
                    lastReadParagraphIndex = stored.lastReadParagraphIndex,
                    lastScrollOffset = stored.lastScrollOffset,
                    isCompleted = stored.isCompleted
                )
            }
        } else {
            scannedChapters
        }

        val currentIndex = if (progressMadeDuringScan) {
            val currentId = fresh.currentChapterId ?: freshChapters.getOrNull(fresh.currentChapterIndex)?.id
            resolveChapterIndex(chapters, currentId, fresh.currentChapterIndex)
        } else {
            resolveChapterIndex(chapters, scanned.currentChapterId, scanned.currentChapterIndex)
        }

        val merged = scanned.copy(
            isArchived = fresh.isArchived,
            webUrl = fresh.webUrl,
            lastUpdated = fresh.lastUpdated,
            isWebNovel = fresh.isWebNovel,
            chapterCount = chapters.size,
            completedCount = chapters.count { it.isCompleted },
            currentChapterIndex = currentIndex,
            currentChapterId = chapters.getOrNull(currentIndex)?.id
        )
        return Pair(merged, chapters)
    }

    /** Index of [chapterId] in [chapters]; [fallbackIndex] clamped to the list when it is not there. */
    fun resolveChapterIndex(chapters: List<Chapter>, chapterId: String?, fallbackIndex: Int): Int {
        val index = if (chapterId != null) chapters.indexOfFirst { it.id == chapterId } else -1
        return if (index >= 0) index else fallbackIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
    }
}
