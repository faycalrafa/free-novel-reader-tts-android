package com.novelarrow.reader.data.repository

import android.content.Context
import android.net.Uri
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

sealed class LibraryUpdateEvent {
    data class ChapterDownloaded(val novelTitle: String, val chapterTitle: String) : LibraryUpdateEvent()
    data class BatchCommitted(val novelTitle: String) : LibraryUpdateEvent()
    data class ProgressUpdated(
        val novelId: String,
        val chapterIndex: Int,
        val chapterId: String?,
        val paragraphIndex: Int,
        val isCompleted: Boolean
    ) : LibraryUpdateEvent()
    object LibraryRefreshed : LibraryUpdateEvent()
    object LibraryChanged : LibraryUpdateEvent()
}

@Serializable
data class ChapterProgressEntry(
    val title: String,
    val fileName: String = "",
    val lastReadParagraphIndex: Int = 0,
    val lastScrollOffset: Int = 0,
    val isCompleted: Boolean = false,
    val orderIndex: Int = 0
)

@Serializable
data class NovelFolderProgress(
    val novelTitle: String,
    val currentChapterIndex: Int = 0,
    val currentChapterTitle: String = "",
    val currentParagraphIndex: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis(),
    val chapters: List<ChapterProgressEntry> = emptyList(),
    val currentChapterId: String? = null
)

enum class ChapterSortPreset {
    NATURAL,
    REVERSE,
    FILE_NAME
}

class LibraryRepository(private val context: Context) {

    private val roomDelegate by lazy { LibraryRoomDelegate(context) }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val webDownloader by lazy { WebNovelDownloadHandler(context, roomDelegate, json) }
    private val rootScanner by lazy { RootDirectoryScanner(context, roomDelegate, json) }
    private val refreshScanner by lazy { LibraryRefreshScanner(context, roomDelegate, json) }
    private val chapterMutationHandler by lazy { ChapterMutationHandler(context, roomDelegate, json) }

    val libraryUpdateEvents: SharedFlow<LibraryUpdateEvent> get() = LibraryStateManager.libraryUpdateEvents

    companion object {
        val libraryUpdateEvents: SharedFlow<LibraryUpdateEvent> = LibraryStateManager.libraryUpdateEvents

        fun notifyLibraryUpdate(event: LibraryUpdateEvent) {
            LibraryStateManager.notifyUpdate(event)
        }

        fun clearCacheForTesting() {
            LibraryStateManager.clearCache()
            com.novelarrow.reader.data.db.AppDatabase.resetForTesting()
        }

        fun normalizeForMatching(s: String): String = NovelDeduplicator.normalizeForMatching(s)

        fun deduplicateNovels(
            novels: List<Novel>,
            chaptersMap: Map<String, List<Chapter>>
        ): List<Novel> = NovelDeduplicator.deduplicateNovels(novels, chaptersMap)

        fun deduplicateChapters(chapters: List<Chapter>): List<Chapter> =
            NovelDeduplicator.deduplicateChapters(chapters)

        fun generateCanonicalChapterId(novelId: String, fileUriOrName: String): String =
            NovelDeduplicator.generateCanonicalChapterId(novelId, fileUriOrName)
    }

    fun readFolderProgress(
        folderUriOrPath: String?,
        novelTitle: String,
        folderDocId: String? = null
    ): NovelFolderProgress? = FolderProgressSync.readFolderProgress(context, folderUriOrPath, novelTitle, folderDocId, json)

    fun writeFolderProgress(
        folderUriOrPath: String?,
        novelTitle: String,
        progress: NovelFolderProgress,
        folderDocId: String? = null
    ) = FolderProgressSync.writeFolderProgress(context, folderUriOrPath, novelTitle, progress, folderDocId, json)

    suspend fun getNovels(includeArchived: Boolean = false): List<Novel> = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val novels = LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                LibraryStateManager.novelsCache = it
                LibraryStateManager.cacheInitialized = true
            }
            if (includeArchived) novels else novels.filter { !it.isArchived }
        }
    }

    suspend fun getNovel(novelId: String): Novel? = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val novels = LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                LibraryStateManager.novelsCache = it
                LibraryStateManager.cacheInitialized = true
            }
            novels.find { it.id == novelId }
        }
    }

    suspend fun getArchivedNovels(): List<Novel> = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val novels = LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                LibraryStateManager.novelsCache = it
                LibraryStateManager.cacheInitialized = true
            }
            novels.filter { it.isArchived }
        }
    }

    suspend fun archiveNovel(novelId: String) = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val currentDb = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            val targetNovel = currentDb.novels.find { it.id == novelId }
            val normTargetTitle = targetNovel?.title?.trim()?.lowercase(Locale.ROOT)
            val updatedNovels = currentDb.novels.map { novel ->
                if (novel.id == novelId || (normTargetTitle != null && novel.title.trim().lowercase(Locale.ROOT) == normTargetTitle)) {
                    novel.copy(isArchived = true)
                } else {
                    novel
                }
            }
            val lastActive = if (currentDb.lastActiveNovelId == novelId) {
                updatedNovels.firstOrNull { !it.isArchived }?.id
            } else {
                currentDb.lastActiveNovelId
            }
            LibraryStateManager.saveDatabaseLocked(roomDelegate, currentDb.copy(novels = updatedNovels, lastActiveNovelId = lastActive))
        }
    }

    suspend fun restoreNovel(novelId: String) = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val currentDb = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            val targetNovel = currentDb.novels.find { it.id == novelId }
            val normTargetTitle = targetNovel?.title?.trim()?.lowercase(Locale.ROOT)
            val updatedNovels = currentDb.novels.map { novel ->
                if (novel.id == novelId || (normTargetTitle != null && novel.title.trim().lowercase(Locale.ROOT) == normTargetTitle)) {
                    novel.copy(isArchived = false)
                } else {
                    novel
                }
            }
            LibraryStateManager.saveDatabaseLocked(roomDelegate, currentDb.copy(novels = updatedNovels))
        }
    }

    suspend fun updateNovelTitle(novelId: String, newTitle: String) = withContext(Dispatchers.IO) {
        if (newTitle.isBlank()) return@withContext
        LibraryStateManager.dbMutex.withLock {
            val currentDb = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            val updatedNovels = currentDb.novels.map { novel ->
                if (novel.id == novelId) {
                    novel.copy(title = newTitle.trim())
                } else {
                    novel
                }
            }
            LibraryStateManager.saveDatabaseLocked(roomDelegate, currentDb.copy(novels = updatedNovels))
        }
    }

    suspend fun getChapters(novelId: String): List<Chapter> = withContext(Dispatchers.IO) {
        LibraryStateManager.chaptersCache[novelId]?.let { return@withContext it }
        LibraryStateManager.dbMutex.withLock {
            LibraryStateManager.chaptersCache[novelId]?.let { return@withLock it }
            val loaded = roomDelegate.loadChaptersForNovel(novelId)
            LibraryStateManager.chaptersCache[novelId] = loaded
            loaded
        }
    }

    suspend fun getChaptersRange(novelId: String, offset: Int, limit: Int): List<Chapter> = withContext(Dispatchers.IO) {
        if (limit <= 0 || offset < 0) return@withContext emptyList()
        roomDelegate.getChaptersRangeForNovel(novelId, offset, limit)
    }

    suspend fun searchNovels(query: String): List<Novel> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        roomDelegate.searchNovelsByTitle(query.trim())
    }

    suspend fun searchChapters(query: String): List<Chapter> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        roomDelegate.searchChaptersByTitle(query.trim())
    }

    suspend fun getLastActiveNovelId(): String? = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            if (LibraryStateManager.lastActiveLoaded) {
                LibraryStateManager.lastActiveNovelIdCache
            } else {
                roomDelegate.loadLastActiveNovelId().also {
                    LibraryStateManager.lastActiveNovelIdCache = it
                    LibraryStateManager.lastActiveLoaded = true
                }
            }
        }
    }

    suspend fun setLastActiveNovelId(novelId: String?) = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            roomDelegate.saveLastActiveNovelId(novelId)
            LibraryStateManager.lastActiveNovelIdCache = novelId
            LibraryStateManager.lastActiveLoaded = true
            LibraryStateManager.cachedDb = LibraryStateManager.cachedDb?.copy(lastActiveNovelId = novelId)
        }
    }

    suspend fun addDownloadedChapter(
        novelTitle: String,
        chapterFile: java.io.File,
        chapterTitle: String,
        chapterNumber: Int,
        sourceUrl: String,
        commitNow: Boolean = true
    ): Novel = webDownloader.addDownloadedChapter(
        novelTitle = novelTitle,
        chapterFile = chapterFile,
        chapterTitle = chapterTitle,
        chapterNumber = chapterNumber,
        sourceUrl = sourceUrl,
        commitNow = commitNow
    )

    suspend fun commitBatch(novelTitle: String? = null) = webDownloader.commitBatch(novelTitle)

    /** Adds the chapters that an import wrote to the download folder of [title] and returns the stored novel. */
    suspend fun addImportedBook(title: String): Novel? {
        webDownloader.commitBatch(title)
        return getNovels(includeArchived = true).firstOrNull { it.title == title }
    }

    /** Runs [block] while no scan looks at the download folders, which would store a half-written book. */
    suspend fun <T> withoutScans(block: suspend () -> T): T = ScanGate.exclusive(block)

    suspend fun scanDownloadedWebNovels(
        forceFullRescan: Boolean = false
    ): List<Novel> = ScanGate.scan { webDownloader.scanDownloadedWebNovels(forceFullRescan) }

    suspend fun createAndLoadSampleNovel(): Novel = webDownloader.createAndLoadSampleNovel()

    suspend fun scanRootDirectory(
        treeUri: Uri,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit = { _, _, _ -> }
    ): List<Novel> = rootScanner.scanRootDirectoryInternal(treeUri.toString(), treeUri, onProgress)

    suspend fun scanRootDirectory(
        folderPath: String,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit = { _, _, _ -> }
    ): List<Novel> = rootScanner.scanRootDirectoryInternal(folderPath, null, onProgress)

    suspend fun refreshAllLinkedFolders(
        forceFullRescan: Boolean = false,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit = { _, _, _ -> }
    ): List<Novel> = refreshScanner.refreshAllLinkedFolders(
        rootScanner = rootScanner,
        onProgress = onProgress,
        forceFullRescan = forceFullRescan
    )

    suspend fun refreshEntireLibrary(
        forceFullRescan: Boolean = false,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit = { _, _, _ -> }
    ): List<Novel> = ScanGate.scan {
        refreshScanner.refreshEntireLibrary(
            rootScanner = rootScanner,
            webDownloader = webDownloader,
            onProgress = onProgress,
            forceFullRescan = forceFullRescan
        )
    }

    suspend fun deleteChapter(
        novelId: String,
        chapterId: String,
        deleteFromDisk: Boolean = false
    ): Pair<Novel?, List<Chapter>> = chapterMutationHandler.deleteChapter(novelId, chapterId, deleteFromDisk)

    suspend fun reorderChapters(
        novelId: String,
        fromIndex: Int,
        toIndex: Int
    ): Pair<Novel?, List<Chapter>> = chapterMutationHandler.reorderChapters(novelId, fromIndex, toIndex)

    suspend fun sortChapters(
        novelId: String,
        preset: ChapterSortPreset
    ): Pair<Novel?, List<Chapter>> = chapterMutationHandler.sortChapters(novelId, preset)

    suspend fun toggleChapterReadStatus(
        novelId: String,
        chapterId: String
    ): Pair<Novel?, List<Chapter>> = chapterMutationHandler.toggleChapterReadStatus(novelId, chapterId)

    suspend fun readChapterContent(chapter: Chapter): String = withContext(Dispatchers.IO) {
        ChapterFileOperations.readChapterContent(context, chapter)
    }

    suspend fun saveChapterContent(chapter: Chapter, newContent: String): Boolean = withContext(Dispatchers.IO) {
        ChapterFileOperations.saveChapterContent(context, chapter, newContent)
    }

    suspend fun updateChapterProgress(
        novelId: String,
        chapterIndex: Int,
        paragraphIndex: Int,
        scrollOffset: Int,
        isCompleted: Boolean,
        chapterId: String? = null
    ): Novel? = chapterMutationHandler.updateChapterProgress(
        novelId = novelId,
        chapterIndex = chapterIndex,
        paragraphIndex = paragraphIndex,
        scrollOffset = scrollOffset,
        isCompleted = isCompleted,
        chapterId = chapterId
    )

    suspend fun deleteNovel(novelId: String, deleteFilesFromDisk: Boolean = false) =
        chapterMutationHandler.deleteNovel(novelId, deleteFilesFromDisk)

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            LibraryStateManager.saveDatabaseLocked(roomDelegate, LibraryDatabase())
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
        }
    }

    fun isSupported(fileName: String?): Boolean = SafTreeScanner.isSupported(fileName)
}

/** Scans may run side by side, but not while an import writes its files. Shared by all repositories. */
private object ScanGate {
    private const val IMPORTING = -1
    private val scans = MutableStateFlow(0)

    suspend fun <T> scan(block: suspend () -> T): T {
        while (true) {
            val running = scans.first { it != IMPORTING }
            if (scans.compareAndSet(running, running + 1)) break
        }
        try {
            return block()
        } finally {
            scans.update { it - 1 }
        }
    }

    suspend fun <T> exclusive(block: suspend () -> T): T {
        while (!scans.compareAndSet(0, IMPORTING)) scans.first { it == 0 }
        try {
            return block()
        } finally {
            scans.value = 0
        }
    }
}
