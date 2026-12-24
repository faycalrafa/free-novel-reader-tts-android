package com.novelarrow.reader.data.repository

import android.content.Context
import com.novelarrow.reader.data.backup.BackupRestoreManager
import com.novelarrow.reader.data.browser.WebNovelDownloader
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.util.FileSchemeUtils
import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Locale

/**
 * The folders inside a NovelReader root belong to the scan of downloaded novels. When such a root is also linked as
 * a folder, both scans find the same novel. This keeps them from storing it twice and joins pairs stored earlier.
 */
internal object TwinNovelMerger {

    private const val TAG = "TwinNovelMerger"
    private const val WEB_PREFIX = "web_novel_"
    private const val FOLDER_PREFIX = "folder_"

    /** The NovelReader roots when [rootDir] is one of them, otherwise null. */
    fun novelReaderRoots(context: Context, rootDir: File?): List<String>? {
        if (rootDir == null) return null
        val roots = BackupRestoreManager.getNovelReaderRoots(context)
        val key = FileIdentityDeduplicator.identityKey(rootDir)
        return if (roots.any { FileIdentityDeduplicator.identityKey(it) == key }) roots.map { it.absolutePath } else null
    }

    /** The [locations] directly inside a NovelReader root. The scan of downloaded novels keeps those up to date. */
    fun insideNovelReaderRoots(context: Context, locations: Collection<String>): Set<String> {
        val folders = locations.associateWith { FileSchemeUtils.toLocalFile(it)?.parentFile }
        if (folders.values.all { it == null }) return emptySet()
        val rootKeys = rootKeys(context)
        return folders.filterValues { it != null && FileIdentityDeduplicator.identityKey(it) in rootKeys }.keys
    }

    private fun rootKeys(context: Context): Set<String> =
        BackupRestoreManager.getNovelReaderRoots(context).mapTo(mutableSetOf()) { FileIdentityDeduplicator.identityKey(it) }

    /** The stored novel that the novel folder [dir] of a NovelReader root already belongs to. */
    suspend fun findOwner(
        novels: List<Novel>,
        dir: File,
        roots: List<String>,
        chaptersOf: suspend (String) -> List<Chapter>
    ): Novel? {
        // A renamed novel keeps its id.
        val ids = setOf(
            WEB_PREFIX + WebNovelDownloader.sanitizeFileName(dir.name),
            FOLDER_PREFIX + Math.abs(dir.absolutePath.hashCode())
        )
        novels.firstOrNull { it.id in ids }?.let { return it }
        val title = NovelDeduplicator.normalizeForMatching(dir.name)
        return novels.firstOrNull {
            NovelDeduplicator.normalizeForMatching(it.title) == title &&
                (it.id.startsWith(WEB_PREFIX) || StoredChapterMerger.hasChapterUnder(chaptersOf(it.id), roots))
        }
    }

    /** Joins the stored pairs. Returns the library afterwards, or null when there was nothing to join. */
    suspend fun joinStored(context: Context, roomDelegate: LibraryRoomDelegate): List<Novel>? =
        LibraryStateManager.dbMutex.withLock {
            val known = LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly()
            if (known.none { it.id.startsWith(FOLDER_PREFIX) }) return@withLock null

            val rootKeys = rootKeys(context)
            val isNovelReaderRoot = { uri: String ->
                FileSchemeUtils.toLocalFile(uri)?.let { FileIdentityDeduplicator.identityKey(it) in rootKeys } == true
            }
            if (findPairs(known, isNovelReaderRoot).isEmpty()) return@withLock null

            val stored = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            val joined = joinPairs(stored, isNovelReaderRoot)
            if (joined === stored) return@withLock null

            LibraryStateManager.saveDatabaseLocked(roomDelegate, joined)
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
            AppLogger.i(TAG, "Joined ${stored.novels.size - joined.novels.size} novels that were stored twice")
            joined.novels
        }

    /** [db] with every pair joined, or [db] itself when no pair meets the conditions. */
    fun joinPairs(db: LibraryDatabase, isNovelReaderRoot: (String) -> Boolean): LibraryDatabase {
        var result = db
        for ((folderId, webId) in findPairs(db.novels, isNovelReaderRoot)) {
            val folder = result.novels.first { it.id == folderId }
            val web = result.novels.first { it.id == webId }
            val (novel, chapters) = merge(
                folder, result.chapters[folderId].orEmpty(), web, result.chapters[webId].orEmpty(),
                result.lastActiveNovelId
            ) ?: continue
            val removedId = if (novel.id == folderId) webId else folderId
            result = result.copy(
                novels = result.novels.mapNotNull {
                    when (it.id) {
                        novel.id -> novel
                        removedId -> null
                        else -> it
                    }
                },
                chapters = result.chapters - removedId + (novel.id to chapters)
            )
        }
        return result
    }

    private fun findPairs(novels: List<Novel>, isNovelReaderRoot: (String) -> Boolean): List<Pair<String, String>> =
        novels.groupBy { NovelDeduplicator.normalizeForMatching(it.title) }.values.mapNotNull { sameTitle ->
            val web = sameTitle.singleOrNull { it.id.startsWith(WEB_PREFIX) } ?: return@mapNotNull null
            val folder = sameTitle.filter { it.id.startsWith(FOLDER_PREFIX) }
                .singleOrNull { isNovelReaderRoot(it.rootTreeUri) } ?: return@mapNotNull null
            folder.id to web.id
        }

    /**
     * One novel in the place of [web] with the id and reading position of the entry that was read last, or of the
     * one with [activeId]: the reader may have it open and saves progress under its id.
     * Null when a chapter of [folder] has no file of the same name in [web].
     */
    fun merge(
        folder: Novel,
        folderChapters: List<Chapter>,
        web: Novel,
        webChapters: List<Chapter>,
        activeId: String? = null
    ): Pair<Novel, List<Chapter>>? {
        val folderByName = folderChapters.associateBy(::fileKey)
        val webByName = webChapters.associateBy(::fileKey)
        // No chapters can also mean that they could not be loaded.
        if (folderChapters.isEmpty() || folderByName.size != folderChapters.size) return null
        if (!webByName.keys.containsAll(folderByName.keys)) return null

        val keepsFolder = when (activeId) {
            folder.id -> true
            web.id -> false
            else -> folder.lastUpdated > web.lastUpdated
        }
        val kept = if (keepsFolder) folder else web
        val keptChapters = if (keepsFolder) folderChapters else webChapters
        val otherByName = if (keepsFolder) webByName else folderByName

        val joined = keptChapters.map { chapter ->
            val other = otherByName[fileKey(chapter)] ?: return@map chapter
            val file = if (keepsFolder) other else chapter
            val furthest = maxOf(chapter, other, compareBy({ it.lastReadParagraphIndex }, { it.lastScrollOffset }))
            chapter.copy(
                fileUri = file.fileUri,
                sizeBytes = file.sizeBytes,
                lastReadParagraphIndex = furthest.lastReadParagraphIndex,
                lastScrollOffset = furthest.lastScrollOffset,
                isCompleted = chapter.isCompleted || other.isCompleted,
                webSourceUrl = chapter.webSourceUrl ?: other.webSourceUrl
            )
        }
        val added = if (keepsFolder) webChapters.filter { fileKey(it) !in folderByName } else emptyList()
        val ordered = if (added.isEmpty()) joined else {
            (joined + added).sortedWith { a, b -> NaturalOrderComparator.compare(a.title, b.title) }
        }
        val chapters = ordered.mapIndexed { index, chapter -> chapter.copy(novelId = kept.id, orderIndex = index) }

        val currentId = kept.currentChapterId ?: keptChapters.getOrNull(kept.currentChapterIndex)?.id
        val currentIndex = ScanCommitMerger.resolveChapterIndex(chapters, currentId, kept.currentChapterIndex)
        val novel = kept.copy(
            rootTreeUri = web.rootTreeUri,
            subfolderPath = web.subfolderPath,
            folderDocId = web.folderDocId,
            isLooseRootFiles = web.isLooseRootFiles,
            isWebNovel = web.isWebNovel,
            webUrl = web.webUrl ?: folder.webUrl,
            dirSignature = web.dirSignature,
            isArchived = folder.isArchived && web.isArchived,
            chapterCount = chapters.size,
            completedCount = chapters.count { it.isCompleted },
            currentChapterIndex = currentIndex,
            currentChapterId = chapters.getOrNull(currentIndex)?.id
        )
        return Pair(novel, chapters)
    }

    private fun fileKey(chapter: Chapter) =
        FileSchemeUtils.extractFileName(chapter.fileUri).lowercase(Locale.ROOT)
}
