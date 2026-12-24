package com.novelarrow.reader.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.util.FileSchemeUtils
import com.novelarrow.reader.data.util.ProgressDebouncer
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

internal class LibraryRefreshScanner(
    private val context: Context,
    private val roomDelegate: LibraryRoomDelegate,
    private val json: Json
) {

    private val TAG = "LibraryRefreshScanner"

    suspend fun refreshAllLinkedFolders(
        rootScanner: RootDirectoryScanner,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit = { _, _, _ -> },
        forceFullRescan: Boolean = false,
        priorChangedCount: Int = 0
    ): List<Novel> = withContext(Dispatchers.IO) {
        val initialNovels = LibraryStateManager.dbMutex.withLock {
            LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                LibraryStateManager.novelsCache = it
                LibraryStateManager.cacheInitialized = true
            }
        }
        val activeNovels = initialNovels.filter { !it.isArchived }

        val distinctRootUris = activeNovels
            .filter { !it.isWebNovel && it.rootTreeUri.isNotBlank() }
            .map { it.rootTreeUri }
            .distinct()
            .let { it - TwinNovelMerger.insideNovelReaderRoots(context, it) }

        AppLogger.i(TAG, "Refreshing linked folders (forceFullRescan=$forceFullRescan). Found ${distinctRootUris.size} root folders to check: $distinctRootUris")

        var totalChangedCount = priorChangedCount
        for (rootUriStr in distinctRootUris) {
            try {
                AppLogger.d(TAG, "Re-scanning root directory: $rootUriStr")
                val (_, changed) = if (rootUriStr.startsWith("content://")) {
                    val uri = Uri.parse(rootUriStr)
                    rootScanner.scanRootDirectoryWithDelta(rootUriStr, uri, onProgress, forceFullRescan)
                } else {
                    rootScanner.scanRootDirectoryWithDelta(rootUriStr, null, onProgress, forceFullRescan)
                }
                totalChangedCount += changed
            } catch (e: SecurityException) {
                AppLogger.w(TAG, "Permission denied re-scanning root directory $rootUriStr during refresh: ${e.message}", e)
            } catch (e: Exception) {
                AppLogger.e(TAG, "Error re-scanning root directory $rootUriStr during refresh: ${e.message}", e)
            }
        }

        // Read updated novel metadata only after directory scans
        val reloadedNovels = LibraryStateManager.dbMutex.withLock {
            LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                LibraryStateManager.novelsCache = it
                LibraryStateManager.cacheInitialized = true
            }
        }
        val refreshedActiveNovels = reloadedNovels.filter { !it.isArchived }

        // For any novels not covered by the distinct root scans (e.g. rootTreeUri is blank), do per-novel scan
        val otherNovels = refreshedActiveNovels.filter { it.rootTreeUri !in distinctRootUris && !it.isWebNovel }
        val coveredByWebScan = TwinNovelMerger.insideNovelReaderRoots(context, otherNovels.map { it.rootTreeUri }.distinct())
        val novelsToRefresh = otherNovels.filter { it.rootTreeUri !in coveredByWebScan }

        if (novelsToRefresh.isEmpty()) {
            AppLogger.i(TAG, "Refresh complete across all linked root folders. Active=${refreshedActiveNovels.size}, changed=$totalChangedCount")
            if (totalChangedCount > 0 || forceFullRescan) {
                LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryRefreshed)
            }
            return@withContext refreshedActiveNovels
        }

        val reloadedDb = LibraryStateManager.dbMutex.withLock { LibraryStateManager.loadDatabaseLocked(roomDelegate) }

        val debouncer = ProgressDebouncer(intervalMs = 80L, onProgress = onProgress)
        var totalFilesToScan = 0
        val filesPerNovel = mutableMapOf<String, List<ScannedFileItem>>()
        val scannedRootPerNovel = mutableMapOf<String, String>()

        for (novel in novelsToRefresh) {
            val treeUriStr = novel.rootTreeUri
            if (treeUriStr.startsWith("content://")) {
                try {
                    val uri = Uri.parse(treeUriStr)
                    val files = mutableListOf<ScannedFileItem>()
                    val targetDocId = novel.folderDocId ?: try {
                        if (DocumentsContract.isDocumentUri(context, uri)) {
                            DocumentsContract.getDocumentId(uri)
                        } else {
                            DocumentsContract.getTreeDocumentId(uri)
                        }
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Failed getting targetDocId for $uri: ${e.message}", e)
                        null
                    }

                    if (targetDocId != null) {
                        if (novel.isLooseRootFiles) {
                            val (_, loose) = SafTreeScanner.querySafChildrenFast(context, uri, targetDocId)
                            files.addAll(loose)
                        } else {
                            SafTreeScanner.collectSafChildrenRecursivelyFast(context, uri, targetDocId, files)
                        }
                    } else {
                        val rootDoc = DocumentFile.fromTreeUri(context, uri)
                        if (rootDoc != null && rootDoc.exists()) {
                            if (novel.isLooseRootFiles) {
                                for (f in rootDoc.listFiles()) {
                                    if (f.isFile && SafTreeScanner.isSupported(f.name)) {
                                        files.add(ScannedFileItem(f.uri.toString(), f.name ?: "", f.length()))
                                    }
                                }
                            } else {
                                SafTreeScanner.collectDocumentFiles(rootDoc, files)
                            }
                        }
                    }
                    filesPerNovel[novel.id] = files
                    // Files found in a tree are named after the tree, not after the folder inside it.
                    scannedRootPerNovel[novel.id] = treeUriStr.substringBefore("/document/")
                    totalFilesToScan += files.size
                } catch (e: SecurityException) {
                    AppLogger.w(TAG, "SAF permission denied scanning novel ${novel.title} (${novel.id}): ${e.message}", e)
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed scanning SAF novel ${novel.title} (${novel.id}): ${e.message}", e)
                }
            } else if (FileSchemeUtils.isLocalFilePath(treeUriStr)) {
                try {
                    val targetPath = novel.subfolderPath ?: treeUriStr.removePrefix("file://")
                    val dir = File(targetPath)
                    if (dir.exists() && dir.isDirectory) {
                        val files = mutableListOf<ScannedFileItem>()
                        var scannedDir = dir
                        if (novel.isLooseRootFiles) {
                            val directFiles = dir.listFiles { f -> f.isFile && SafTreeScanner.isSupported(f.name) } ?: emptyArray()
                            for (f in directFiles) {
                                files.add(ScannedFileItem(f.absolutePath, f.name, f.length()))
                            }
                        } else {
                            val sharesRoot = novel.subfolderPath == null && novelsToRefresh.count { it.rootTreeUri == treeUriStr } > 1
                            if (sharesRoot) {
                                val sub = File(dir, novel.title)
                                if (sub.exists() && sub.isDirectory) scannedDir = sub
                            }
                            SafTreeScanner.collectLocalFiles(scannedDir, files)
                        }
                        filesPerNovel[novel.id] = files
                        scannedRootPerNovel[novel.id] = scannedDir.path
                        totalFilesToScan += files.size
                    }
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed scanning local novel ${novel.title} (${novel.id}): ${e.message}", e)
                }
            }
        }

        var processedFilesCount = 0
        val scannedNovels = mutableMapOf<String, Novel>()
        val scannedChapters = mutableMapOf<String, List<Chapter>>()
        val snapshotLastUpdated = novelsToRefresh.associate { it.id to it.lastUpdated }

        for (novel in novelsToRefresh) {
            val files = filesPerNovel[novel.id]
            if (files != null && files.isNotEmpty()) {
                val existingChaps = reloadedDb.chapters[novel.id] ?: emptyList()
                val folderProgress = FolderProgressSync.readFolderProgress(
                    context = context,
                    folderUriOrPath = novel.subfolderPath ?: novel.rootTreeUri,
                    novelTitle = novel.title,
                    folderDocId = novel.folderDocId,
                    json = json
                )

                val folderChaps = NovelDeduplicator.reconcileAndSortChapters(
                    novelId = novel.id,
                    novelTitle = novel.title,
                    scannedFiles = files,
                    existingChapters = existingChaps,
                    folderProgress = folderProgress
                ) { _, _, name ->
                    processedFilesCount++
                    debouncer.report(processedFilesCount, totalFilesToScan, name)
                }
                val newChaps = StoredChapterMerger.merge(
                    scanned = folderChaps,
                    stored = existingChaps,
                    scannedRoots = listOf(scannedRootPerNovel.getValue(novel.id))
                )

                val useFolderProgress = folderProgress != null && folderProgress.lastUpdated > novel.lastUpdated
                val targetChapterId = if (useFolderProgress) {
                    folderProgress.currentChapterId ?: novel.currentChapterId
                } else {
                    novel.currentChapterId ?: folderProgress?.currentChapterId
                }
                val targetChapterTitle = if (useFolderProgress) folderProgress.currentChapterTitle.ifBlank { null } else null
                val resolvedIndex = if (targetChapterId != null) {
                    val idx = newChaps.indexOfFirst { it.id == targetChapterId }
                    if (idx >= 0) idx else (if (useFolderProgress) folderProgress.currentChapterIndex else novel.currentChapterIndex)
                } else if (!targetChapterTitle.isNullOrBlank()) {
                    val idx = newChaps.indexOfFirst { it.title.equals(targetChapterTitle, ignoreCase = true) }
                    if (idx >= 0) idx else novel.currentChapterIndex
                } else {
                    if (useFolderProgress) folderProgress.currentChapterIndex else novel.currentChapterIndex
                }.coerceIn(0, (newChaps.size - 1).coerceAtLeast(0))

                val completedCount = newChaps.count { it.isCompleted }
                val refreshedNovel = novel.copy(
                    chapterCount = newChaps.size,
                    completedCount = completedCount,
                    currentChapterIndex = resolvedIndex,
                    currentChapterId = newChaps.getOrNull(resolvedIndex)?.id
                )
                scannedNovels[novel.id] = refreshedNovel
                scannedChapters[novel.id] = newChaps
                totalChangedCount++
            }
        }

        val deduplicatedNovels = LibraryStateManager.dbMutex.withLock {
            // Merge into the library as it is now: it may have changed while files were being scanned.
            val currentDb = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            val mergedChapters = currentDb.chapters.toMutableMap()
            val mergedNovels = currentDb.novels.map { fresh ->
                val scanned = scannedNovels[fresh.id] ?: return@map fresh
                val (novel, chapters) = ScanCommitMerger.merge(
                    scanned = scanned,
                    scannedChapters = scannedChapters[fresh.id] ?: emptyList(),
                    snapshotLastUpdated = snapshotLastUpdated[fresh.id],
                    fresh = fresh,
                    freshChapters = currentDb.chapters[fresh.id] ?: emptyList()
                )
                mergedChapters[fresh.id] = chapters
                novel
            }
            val deduplicated = NovelDeduplicator.deduplicateNovels(mergedNovels, mergedChapters)
            if (totalChangedCount > 0 || forceFullRescan) {
                LibraryStateManager.saveDatabaseLocked(
                    roomDelegate,
                    currentDb.copy(novels = deduplicated, chapters = mergedChapters)
                )
                LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryRefreshed)
            }
            deduplicated.filter { !it.isArchived }
        }
        debouncer.report(totalFilesToScan, totalFilesToScan, AppText.get(R.string.data_scan_complete))
        deduplicatedNovels
    }

    suspend fun refreshEntireLibrary(
        rootScanner: RootDirectoryScanner,
        webDownloader: WebNovelDownloadHandler,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit = { _, _, _ -> },
        forceFullRescan: Boolean = false
    ): List<Novel> = withContext(Dispatchers.IO) {
        AppLogger.i(TAG, "Refreshing entire library (forceFullRescan=$forceFullRescan)...")
        val (_, webChanged) = webDownloader.scanDownloadedWebNovelsWithDelta(forceFullRescan)
        refreshAllLinkedFolders(
            rootScanner = rootScanner,
            onProgress = onProgress,
            forceFullRescan = forceFullRescan,
            priorChangedCount = webChanged
        )
    }
}
