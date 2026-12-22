package com.novelarrow.reader.data.repository

import android.content.Context
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

internal class ChapterMutationHandler(
    private val context: Context,
    private val roomDelegate: LibraryRoomDelegate,
    @Suppress("unused") private val json: Json
) {

    private val TAG = "ChapterMutationHandler"

    private suspend fun getNovelsLocked(): List<Novel> {
        return LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
            LibraryStateManager.novelsCache = it
        }
    }

    private suspend fun getChaptersLocked(novelId: String): List<Chapter> {
        return LibraryStateManager.chaptersCache[novelId] ?: roomDelegate.loadChaptersForNovel(novelId).also {
            LibraryStateManager.chaptersCache[novelId] = it
        }
    }

    private fun updateCachesLocked(
        updatedNovels: List<Novel>,
        novelId: String,
        updatedChapters: List<Chapter>?,
        lastActiveNovelId: String? = null,
        updateLastActive: Boolean = false
    ) {
        LibraryStateManager.novelsCache = updatedNovels
        if (updatedChapters != null) {
            LibraryStateManager.chaptersCache[novelId] = updatedChapters
        } else {
            LibraryStateManager.chaptersCache.remove(novelId)
        }
        if (updateLastActive) {
            LibraryStateManager.lastActiveNovelIdCache = lastActiveNovelId
            LibraryStateManager.lastActiveLoaded = true
        }
        LibraryStateManager.cachedDb?.let { cached ->
            val chaptersMap = cached.chapters.toMutableMap().apply {
                if (updatedChapters != null) put(novelId, updatedChapters) else remove(novelId)
            }
            LibraryStateManager.cachedDb = cached.copy(
                novels = updatedNovels,
                chapters = chaptersMap,
                lastActiveNovelId = if (updateLastActive) lastActiveNovelId else cached.lastActiveNovelId
            )
        }
    }

    private fun buildFolderProgress(novel: Novel, chapters: List<Chapter>): NovelFolderProgress {
        val currentChap = chapters.getOrNull(novel.currentChapterIndex)
        return NovelFolderProgress(
            novelTitle = novel.title,
            currentChapterIndex = novel.currentChapterIndex,
            currentChapterTitle = currentChap?.title ?: "",
            currentParagraphIndex = currentChap?.lastReadParagraphIndex ?: 0,
            chapters = chapters.map { ch ->
                ChapterProgressEntry(
                    title = ch.title,
                    fileName = try {
                        File(ch.fileUri).name
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed deriving fileName for chapter '${ch.title}': ${e.message}", e)
                        ch.title
                    },
                    lastReadParagraphIndex = ch.lastReadParagraphIndex,
                    lastScrollOffset = ch.lastScrollOffset,
                    isCompleted = ch.isCompleted,
                    orderIndex = ch.orderIndex
                )
            },
            currentChapterId = novel.currentChapterId
        )
    }

    suspend fun deleteChapter(
        novelId: String,
        chapterId: String,
        deleteFromDisk: Boolean = false
    ): Pair<Novel?, List<Chapter>> = withContext(Dispatchers.IO) {
        val result: Triple<Boolean, Novel?, List<Chapter>> = LibraryStateManager.dbMutex.withLock {
            val currentNovels = getNovelsLocked()
            val chapterList = getChaptersLocked(novelId).toMutableList()
            if (chapterList.isEmpty()) {
                return@withLock Triple(false, null, emptyList())
            }
            val targetChap = chapterList.firstOrNull { it.id == chapterId }
                ?: return@withLock Triple(false, currentNovels.firstOrNull { it.id == novelId }, chapterList)

            if (deleteFromDisk) {
                ChapterFileOperations.deleteSingleChapterFile(context, targetChap)
            }

            val deletedIndex = chapterList.indexOf(targetChap)
            val chaptersBefore = chapterList.toList()
            chapterList.remove(targetChap)
            val reindexedChapters = chapterList.mapIndexed { idx, ch ->
                ch.copy(orderIndex = idx)
            }

            val updatedNovels = currentNovels.map { nov ->
                if (nov.id == novelId) {
                    val currentId = nov.currentChapterId?.takeIf { id -> chaptersBefore.any { it.id == id } }
                        ?: chaptersBefore.getOrNull(nov.currentChapterIndex)?.id
                    // When the current chapter is the deleted one, the chapter now at its index takes over.
                    val newIdx = ScanCommitMerger.resolveChapterIndex(reindexedChapters, currentId, deletedIndex)
                    nov.copy(
                        chapterCount = reindexedChapters.size,
                        completedCount = reindexedChapters.count { it.isCompleted },
                        currentChapterIndex = newIdx,
                        currentChapterId = reindexedChapters.getOrNull(newIdx)?.id,
                        lastUpdated = System.currentTimeMillis()
                    )
                } else nov
            }

            val upNovel = updatedNovels.firstOrNull { it.id == novelId }
            updateCachesLocked(updatedNovels, novelId, reindexedChapters)
            roomDelegate.deleteChapterById(chapterId, reindexedChapters, upNovel)
            Triple(true, upNovel, reindexedChapters)
        }

        val (mutated, upNovel, reindexedChapters) = result
        if (mutated) {
            if (upNovel != null) {
                BackgroundPersistenceQueue.enqueueFolderProgress(
                    context = context,
                    novel = upNovel,
                    chapters = reindexedChapters,
                    progress = buildFolderProgress(upNovel, reindexedChapters)
                )
            }
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
        }
        Pair(upNovel, reindexedChapters)
    }

    suspend fun reorderChapters(
        novelId: String,
        fromIndex: Int,
        toIndex: Int
    ): Pair<Novel?, List<Chapter>> = withContext(Dispatchers.IO) {
        val result: Triple<Boolean, Novel?, List<Chapter>> = LibraryStateManager.dbMutex.withLock {
            val currentNovels = getNovelsLocked()
            val chapterList = getChaptersLocked(novelId).toMutableList()
            if (chapterList.isEmpty()) {
                return@withLock Triple(false, null, emptyList())
            }
            if (fromIndex !in chapterList.indices || toIndex !in chapterList.indices || fromIndex == toIndex) {
                return@withLock Triple(false, currentNovels.firstOrNull { it.id == novelId }, chapterList)
            }

            val movedItem = chapterList.removeAt(fromIndex)
            chapterList.add(toIndex, movedItem)

            val reindexedChapters = chapterList.mapIndexed { idx, ch ->
                ch.copy(orderIndex = idx)
            }

            val updatedNovels = currentNovels.map { nov ->
                if (nov.id == novelId) {
                    val currentIdx = nov.currentChapterIndex
                    val newCurrentIdx = when (currentIdx) {
                        fromIndex -> toIndex
                        in (fromIndex + 1)..toIndex -> currentIdx - 1
                        in toIndex until fromIndex -> currentIdx + 1
                        else -> currentIdx
                    }
                    val boundedIdx = newCurrentIdx.coerceIn(0, (reindexedChapters.size - 1).coerceAtLeast(0))
                    nov.copy(
                        currentChapterIndex = boundedIdx,
                        currentChapterId = reindexedChapters.getOrNull(boundedIdx)?.id,
                        lastUpdated = System.currentTimeMillis()
                    )
                } else nov
            }

            val updatedNovel = updatedNovels.firstOrNull { it.id == novelId }
            updateCachesLocked(updatedNovels, novelId, reindexedChapters)
            if (updatedNovel != null) {
                roomDelegate.saveNovelWithChaptersDiffed(updatedNovel, reindexedChapters)
            }
            Triple(true, updatedNovel, reindexedChapters)
        }

        val (mutated, updatedNovel, reindexedChapters) = result
        if (mutated) {
            if (updatedNovel != null) {
                BackgroundPersistenceQueue.enqueueFolderProgress(
                    context = context,
                    novel = updatedNovel,
                    chapters = reindexedChapters,
                    progress = buildFolderProgress(updatedNovel, reindexedChapters)
                )
            }
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
        }
        Pair(updatedNovel, reindexedChapters)
    }

    suspend fun sortChapters(
        novelId: String,
        preset: ChapterSortPreset
    ): Pair<Novel?, List<Chapter>> = withContext(Dispatchers.IO) {
        val result: Triple<Boolean, Novel?, List<Chapter>> = LibraryStateManager.dbMutex.withLock {
            val currentNovels = getNovelsLocked()
            val chapterList = getChaptersLocked(novelId)
            val targetNovel = currentNovels.firstOrNull { it.id == novelId }
            if (targetNovel == null || chapterList.isEmpty()) {
                return@withLock Triple(false, targetNovel, chapterList)
            }
            val activeChapter = if (targetNovel.currentChapterIndex in chapterList.indices) {
                chapterList[targetNovel.currentChapterIndex]
            } else null

            val sorted = when (preset) {
                ChapterSortPreset.NATURAL -> chapterList.sortedWith { a, b ->
                    NaturalOrderComparator.compare(a.title, b.title)
                }
                ChapterSortPreset.REVERSE -> chapterList.reversed()
                ChapterSortPreset.FILE_NAME -> chapterList.sortedWith { a, b ->
                    val aFile = try {
                        File(a.fileUri).name
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed deriving fileName for sort '${a.title}': ${e.message}", e)
                        a.title
                    }
                    val bFile = try {
                        File(b.fileUri).name
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed deriving fileName for sort '${b.title}': ${e.message}", e)
                        b.title
                    }
                    aFile.compareTo(bFile, ignoreCase = true)
                }
            }

            val reindexedChapters = sorted.mapIndexed { idx, ch ->
                ch.copy(orderIndex = idx)
            }

            val newActiveIndex = if (activeChapter != null) {
                val idx = reindexedChapters.indexOfFirst { it.id == activeChapter.id }
                if (idx >= 0) idx else 0
            } else 0

            val updatedNovels = currentNovels.map { nov ->
                if (nov.id == novelId) {
                    nov.copy(
                        currentChapterIndex = newActiveIndex,
                        currentChapterId = reindexedChapters.getOrNull(newActiveIndex)?.id,
                        lastUpdated = System.currentTimeMillis()
                    )
                } else nov
            }

            val updatedNovel = updatedNovels.firstOrNull { it.id == novelId }
            updateCachesLocked(updatedNovels, novelId, reindexedChapters)
            if (updatedNovel != null) {
                roomDelegate.saveNovelWithChaptersDiffed(updatedNovel, reindexedChapters)
            }
            Triple(true, updatedNovel, reindexedChapters)
        }

        val (mutated, updatedNovel, reindexedChapters) = result
        if (mutated) {
            if (updatedNovel != null) {
                BackgroundPersistenceQueue.enqueueFolderProgress(
                    context = context,
                    novel = updatedNovel,
                    chapters = reindexedChapters,
                    progress = buildFolderProgress(updatedNovel, reindexedChapters)
                )
            }
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
        }
        Pair(updatedNovel, reindexedChapters)
    }

    suspend fun toggleChapterReadStatus(
        novelId: String,
        chapterId: String
    ): Pair<Novel?, List<Chapter>> = withContext(Dispatchers.IO) {
        val result: Triple<Boolean, Novel?, List<Chapter>> = LibraryStateManager.dbMutex.withLock {
            val currentNovels = getNovelsLocked()
            val chapters = getChaptersLocked(novelId).toMutableList()
            if (chapters.isEmpty()) {
                return@withLock Triple(false, null, emptyList())
            }
            val idx = chapters.indexOfFirst { it.id == chapterId }
            if (idx == -1) {
                return@withLock Triple(false, currentNovels.firstOrNull { it.id == novelId }, chapters)
            }

            val target = chapters[idx]
            val newCompleted = !target.isCompleted
            chapters[idx] = target.copy(isCompleted = newCompleted)

            val completedCount = chapters.count { it.isCompleted }
            val now = System.currentTimeMillis()
            val updatedNovels = currentNovels.map { nov ->
                if (nov.id == novelId) {
                    nov.copy(
                        completedCount = completedCount,
                        lastUpdated = now
                    )
                } else nov
            }

            val updatedNovel = updatedNovels.firstOrNull { it.id == novelId }
            updateCachesLocked(updatedNovels, novelId, chapters)
            roomDelegate.updateChapterCompleted(
                chapterId = chapterId,
                isCompleted = newCompleted,
                novelId = novelId,
                completedCount = completedCount,
                timestamp = now
            )
            Triple(true, updatedNovel, chapters)
        }

        val (mutated, updatedNovel, chapters) = result
        if (mutated) {
            if (updatedNovel != null) {
                BackgroundPersistenceQueue.enqueueFolderProgress(
                    context = context,
                    novel = updatedNovel,
                    chapters = chapters,
                    progress = buildFolderProgress(updatedNovel, chapters)
                )
            }
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
        }
        Pair(updatedNovel, chapters)
    }

    suspend fun updateChapterProgress(
        novelId: String,
        chapterIndex: Int,
        paragraphIndex: Int,
        scrollOffset: Int,
        isCompleted: Boolean,
        chapterId: String? = null
    ): Novel? = withContext(Dispatchers.IO) {
        data class ProgressResult(
            val novel: Novel,
            val chapters: List<Chapter>,
            val targetChapterIndex: Int,
            val targetChapterId: String?,
            val newIsCompleted: Boolean
        )

        val result: ProgressResult? = LibraryStateManager.dbMutex.withLock {
            val currentNovels = getNovelsLocked()
            val chapters = getChaptersLocked(novelId).toMutableList()
            val idIndex = if (chapterId != null) chapters.indexOfFirst { it.id == chapterId } else -1
            val targetIndex = if (idIndex >= 0) idIndex else chapterIndex
            if (targetIndex !in chapters.indices) return@withLock null

            val target = chapters[targetIndex]
            val newIsCompleted = isCompleted || target.isCompleted
            chapters[targetIndex] = target.copy(
                lastReadParagraphIndex = paragraphIndex,
                lastScrollOffset = scrollOffset,
                isCompleted = newIsCompleted
            )

            val targetChapterId = target.id
            val now = System.currentTimeMillis()

            // Counting a long novel after every paragraph is wasteful; the count only moves with this flag.
            val storedNovel = currentNovels.firstOrNull { it.id == novelId } ?: return@withLock null
            val completedCount = if (newIsCompleted != target.isCompleted) {
                chapters.count { it.isCompleted }
            } else {
                storedNovel.completedCount
            }

            val updatedNovels = currentNovels.map { novel ->
                if (novel.id == novelId) {
                    novel.copy(
                        currentChapterIndex = targetIndex,
                        currentChapterId = targetChapterId,
                        completedCount = completedCount,
                        lastUpdated = now
                    )
                } else novel
            }

            val targetNovel = updatedNovels.firstOrNull { it.id == novelId } ?: return@withLock null

            if (!LibraryStateManager.lastActiveLoaded || LibraryStateManager.lastActiveNovelIdCache != novelId) {
                roomDelegate.saveLastActiveNovelId(novelId)
            }
            roomDelegate.updateParagraphProgress(
                novelId = novelId,
                chapterIndex = targetIndex,
                paragraphIndex = paragraphIndex,
                scrollOffset = scrollOffset,
                isCompleted = isCompleted,
                targetChapterId = targetChapterId,
                completedCount = completedCount,
                timestamp = now
            )

            updateCachesLocked(
                updatedNovels = updatedNovels,
                novelId = novelId,
                updatedChapters = chapters,
                lastActiveNovelId = novelId,
                updateLastActive = true
            )
            LibraryStateManager.lastFolderProgressTimeMs = now

            ProgressResult(targetNovel, chapters, targetIndex, targetChapterId, newIsCompleted)
        }

        if (result == null) return@withContext null

        BackgroundPersistenceQueue.enqueueFolderProgress(
            context = context,
            novel = result.novel,
            chapters = result.chapters
        )
        LibraryStateManager.notifyUpdate(
            LibraryUpdateEvent.ProgressUpdated(
                novelId = novelId,
                chapterIndex = result.targetChapterIndex,
                chapterId = result.targetChapterId,
                paragraphIndex = paragraphIndex,
                isCompleted = result.newIsCompleted
            )
        )
        result.novel
    }

    suspend fun deleteNovel(novelId: String, deleteFilesFromDisk: Boolean = false) = withContext(Dispatchers.IO) {
        val result: Pair<List<Novel>, String?>? = LibraryStateManager.dbMutex.withLock {
            val currentNovels = getNovelsLocked()
            val targetNovel = currentNovels.find { it.id == novelId } ?: return@withLock null
            val chapters = getChaptersLocked(novelId)

            if (deleteFilesFromDisk) {
                ChapterFileOperations.deleteNovelFilesFromDisk(context, targetNovel, chapters)
            } else {
                ChapterFileOperations.archiveNovelFiles(context, targetNovel)
            }

            val updatedNovels = currentNovels.filterNot { it.id == novelId }
            val currentLastActive = if (LibraryStateManager.lastActiveLoaded) {
                LibraryStateManager.lastActiveNovelIdCache
            } else {
                roomDelegate.loadLastActiveNovelId()
            }
            val lastActive = if (currentLastActive == novelId) updatedNovels.firstOrNull()?.id else currentLastActive

            updateCachesLocked(
                updatedNovels = updatedNovels,
                novelId = novelId,
                updatedChapters = null,
                lastActiveNovelId = lastActive,
                updateLastActive = true
            )
            roomDelegate.deleteNovelDirect(novelId, lastActive)
            Pair(updatedNovels, lastActive)
        }

        if (result != null) {
            BackgroundPersistenceQueue.enqueueLibraryBackup(
                context = context,
                novels = result.first,
                lastActiveNovelId = result.second
            )
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
        }
    }
}
