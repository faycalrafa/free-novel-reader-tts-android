package com.novelarrow.reader.data.repository

import android.content.Context
import android.os.Environment
import com.novelarrow.reader.data.backup.BackupRestoreManager
import com.novelarrow.reader.data.browser.WebNovelDownloader
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.data.util.SampleQuantumContent
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

internal class WebNovelDownloadHandler(
    private val context: Context,
    private val roomDelegate: LibraryRoomDelegate,
    private val json: Json
) {

    private val TAG = "WebNovelDownloadHandler"
    private val scanMutex = Mutex()
    @Volatile
    private var lastCompletedScanMs: Long = 0L
    @Volatile
    private var completedScanEpoch: Long = 0L

    private fun collectFilesRecursively(dir: File, baseDir: File = dir): List<Pair<File, String>> {
        val result = mutableListOf<Pair<File, String>>()
        val children = dir.listFiles() ?: return result
        for (child in children) {
            if (child.name.startsWith(".")) continue
            if (child.isDirectory) {
                result.addAll(collectFilesRecursively(child, baseDir))
            } else if (child.isFile && SafTreeScanner.isSupported(child.name)) {
                val relPath = child.relativeTo(baseDir).path.replace(File.separatorChar, '/')
                result.add(Pair(child, relPath))
            }
        }
        return result
    }

    private fun downloadRoots(folder: File): List<String> =
        (BackupRestoreManager.getNovelReaderRoots(context) + folder).map { it.absolutePath }

    /** The downloaded novel itself, or else a same-title novel, first the one that already has files of [folder]. */
    private fun findStoredNovel(db: LibraryDatabase, novelId: String, novelTitle: String, folder: File): Novel? {
        db.novels.firstOrNull { it.id == novelId }?.let { return it }
        val sameTitle = db.novels.filter { it.title.equals(novelTitle, ignoreCase = true) }
        return sameTitle.firstOrNull {
            StoredChapterMerger.hasChapterUnder(db.chapters[it.id] ?: emptyList(), listOf(folder.absolutePath))
        } ?: sameTitle.firstOrNull()
    }

    /** Novel to store after a download. A novel whose files are elsewhere keeps its folder and type. */
    private fun novelAfterDownload(
        existing: Novel?,
        novelId: String,
        novelTitle: String,
        storedChapters: List<Chapter>,
        chapters: List<Chapter>,
        folder: File,
        roots: List<String>,
        webUrl: String?
    ): Novel {
        val currentIndex = ScanCommitMerger.resolveChapterIndex(
            chapters = chapters,
            chapterId = existing?.currentChapterId,
            fallbackIndex = existing?.currentChapterIndex ?: 0
        )
        val base = if (existing != null && StoredChapterMerger.isStoredOutside(existing, storedChapters, roots)) {
            existing.copy(isArchived = false)
        } else {
            Novel(
                id = novelId,
                title = novelTitle,
                rootTreeUri = folder.absolutePath,
                isWebNovel = true,
                subfolderPath = folder.absolutePath
            )
        }
        return base.copy(
            chapterCount = chapters.size,
            completedCount = chapters.count { it.isCompleted },
            currentChapterIndex = currentIndex,
            currentChapterId = chapters.getOrNull(currentIndex)?.id,
            lastUpdated = System.currentTimeMillis(),
            webUrl = webUrl
        )
    }

    /** [updated] replaces its old entry and same-title duplicates, but not another novel with files elsewhere. */
    private fun replaceNovel(db: LibraryDatabase, updated: Novel, novelTitle: String, roots: List<String>): List<Novel> =
        db.novels.filter {
            it.id != updated.id && (!it.title.equals(novelTitle, ignoreCase = true) ||
                StoredChapterMerger.isStoredOutside(it, db.chapters[it.id] ?: emptyList(), roots))
        } + updated

    suspend fun addDownloadedChapter(
        novelTitle: String,
        chapterFile: File,
        chapterTitle: String,
        chapterNumber: Int,
        sourceUrl: String,
        commitNow: Boolean = true
    ): Novel = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val safeTitle = WebNovelDownloader.sanitizeFileName(novelTitle)
            val targetNovelId = "web_novel_${safeTitle}"
            val folder = chapterFile.parentFile ?: WebNovelDownloader.getNovelDownloadDirectory(context, novelTitle)

            val currentDb = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            val existingNovel = findStoredNovel(currentDb, targetNovelId, novelTitle, folder)
            val existingChapters = (if (existingNovel != null) currentDb.chapters[existingNovel.id] else null)
                ?: currentDb.chapters[targetNovelId] ?: emptyList()

            // Chapters belong to the stored novel, which may be a folder novel with the same title.
            val novelId = existingNovel?.id ?: targetNovelId

            val updatedChapters = existingChapters.toMutableList()
            val existingIdx = updatedChapters.indexOfFirst {
                it.fileUri == chapterFile.absolutePath || it.title == chapterFile.nameWithoutExtension
            }

            val newChapter = Chapter(
                id = if (existingIdx >= 0) updatedChapters[existingIdx].id else "${novelId}_${chapterFile.name}",
                novelId = novelId,
                title = chapterFile.nameWithoutExtension,
                fileUri = chapterFile.absolutePath,
                orderIndex = if (existingIdx >= 0) updatedChapters[existingIdx].orderIndex else updatedChapters.size,
                sizeBytes = chapterFile.length(),
                lastReadParagraphIndex = if (existingIdx >= 0) updatedChapters[existingIdx].lastReadParagraphIndex else 0,
                lastScrollOffset = if (existingIdx >= 0) updatedChapters[existingIdx].lastScrollOffset else 0,
                isCompleted = if (existingIdx >= 0) updatedChapters[existingIdx].isCompleted else false,
                webSourceUrl = sourceUrl.ifBlank { if (existingIdx >= 0) updatedChapters[existingIdx].webSourceUrl else null }
            )

            if (existingIdx >= 0) {
                updatedChapters[existingIdx] = newChapter
            } else {
                updatedChapters.add(newChapter)
            }

            val roots = downloadRoots(folder)
            val updatedNovel = novelAfterDownload(
                existing = existingNovel,
                novelId = novelId,
                novelTitle = novelTitle,
                storedChapters = existingChapters,
                chapters = updatedChapters,
                folder = folder,
                roots = roots,
                webUrl = sourceUrl.ifBlank { existingNovel?.webUrl }
            )
            val updatedNovels = replaceNovel(currentDb, updatedNovel, novelTitle, roots)

            val updatedChaptersMap = currentDb.chapters.toMutableMap().apply {
                put(updatedNovel.id, updatedChapters)
                if (existingNovel != null && existingNovel.id != updatedNovel.id) {
                    remove(existingNovel.id)
                }
            }

            val newDb = currentDb.copy(
                novels = updatedNovels,
                chapters = updatedChaptersMap,
                lastActiveNovelId = currentDb.lastActiveNovelId ?: updatedNovel.id
            )

            if (commitNow) {
                LibraryStateManager.saveDatabaseLocked(roomDelegate, newDb)
            } else {
                LibraryStateManager.cachedDb = newDb
                val now = System.currentTimeMillis()
                if (now - LibraryStateManager.lastSaveTimeMs > 3000L) {
                    LibraryStateManager.lastSaveTimeMs = now
                    LibraryStateManager.saveDatabaseLocked(roomDelegate, newDb)
                }
            }

            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.ChapterDownloaded(novelTitle, chapterTitle))
            updatedNovel
        }
    }

    suspend fun commitBatch(novelTitle: String? = null) = withContext(Dispatchers.IO) {
        LibraryStateManager.dbMutex.withLock {
            val currentDb = LibraryStateManager.loadDatabaseLocked(roomDelegate)
            if (novelTitle != null) {
                val safeTitle = WebNovelDownloader.sanitizeFileName(novelTitle)
                val targetNovelId = "web_novel_${safeTitle}"
                val folder = WebNovelDownloader.getNovelDownloadDirectory(context, novelTitle)
                val files = collectFilesRecursively(folder)
                    .sortedWith { a, b -> NaturalOrderComparator.compare(a.second, b.second) }

                if (files.isNotEmpty()) {
                    val existingNovel = findStoredNovel(currentDb, targetNovelId, novelTitle, folder)
                    val existingChapters = (if (existingNovel != null) currentDb.chapters[existingNovel.id] else null)
                        ?: currentDb.chapters[targetNovelId] ?: emptyList()
                    val novelId = existingNovel?.id ?: targetNovelId
                    val downloaded = files.mapIndexed { index, (file, relPath) ->
                        Chapter(
                            id = NovelDeduplicator.generateCanonicalChapterId(novelId, file.name),
                            novelId = novelId,
                            title = relPath.substringBeforeLast('.'),
                            fileUri = file.absolutePath,
                            orderIndex = index,
                            sizeBytes = file.length()
                        )
                    }
                    val chapters = StoredChapterMerger.merge(
                        scanned = NovelDeduplicator.deduplicateChapters(downloaded),
                        stored = existingChapters,
                        scannedRoots = listOf(folder.absolutePath)
                    )

                    val roots = downloadRoots(folder)
                    val updatedNovel = novelAfterDownload(
                        existing = existingNovel,
                        novelId = novelId,
                        novelTitle = novelTitle,
                        storedChapters = existingChapters,
                        chapters = chapters,
                        folder = folder,
                        roots = roots,
                        webUrl = existingNovel?.webUrl
                    )
                    val updatedNovels = replaceNovel(currentDb, updatedNovel, novelTitle, roots)

                    val updatedChaptersMap = currentDb.chapters.toMutableMap().apply {
                        put(updatedNovel.id, chapters)
                    }

                    LibraryStateManager.saveDatabaseLocked(
                        roomDelegate,
                        currentDb.copy(
                            novels = updatedNovels,
                            chapters = updatedChaptersMap,
                            lastActiveNovelId = currentDb.lastActiveNovelId ?: updatedNovel.id
                        )
                    )
                    LibraryStateManager.notifyUpdate(LibraryUpdateEvent.BatchCommitted(novelTitle))
                    return@withContext
                }
            }
            LibraryStateManager.saveDatabaseLocked(roomDelegate, currentDb)
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.BatchCommitted(novelTitle ?: ""))
        }
    }

    suspend fun scanDownloadedWebNovels(forceFullRescan: Boolean = false): List<Novel> =
        scanDownloadedWebNovelsWithDelta(forceFullRescan).first

    internal suspend fun scanDownloadedWebNovelsWithDelta(
        forceFullRescan: Boolean = false
    ): Pair<List<Novel>, Int> {
        val callStartMs = System.currentTimeMillis()
        val entryEpoch = completedScanEpoch
        return withContext(Dispatchers.IO) {
            scanMutex.withLock {
                // Step A: Short lock to snapshot cached novel metadata only
                val currentNovels = LibraryStateManager.dbMutex.withLock {
                    LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                        LibraryStateManager.novelsCache = it
                        LibraryStateManager.cacheInitialized = true
                    }
                }
                if (!forceFullRescan && completedScanEpoch != entryEpoch && lastCompletedScanMs >= callStartMs) {
                    return@withLock Pair(currentNovels.filter { !it.isArchived }, 0)
                }

                // Step B: Lock-free disk scan with multi-root directory-fingerprint delta skip
                val changedNovelsByNorm = mutableMapOf<String, Novel>()
                val changedChaptersByNovelId = mutableMapOf<String, List<Chapter>>()
                var skippedCount = 0

                val rootCandidates = FileIdentityDeduplicator.deduplicateDirectories(
                    BackupRestoreManager.getNovelReaderRoots(context)
                        .filter { it.exists() && it.isDirectory }
                ).toMutableList()
                if (rootCandidates.isEmpty()) {
                    val extDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    if (extDir != null) {
                        val fallback = File(extDir, "NovelReader")
                        fallback.mkdirs()
                        rootCandidates.add(fallback)
                    }
                }

                val rootPaths = (BackupRestoreManager.getNovelReaderRoots(context) + rootCandidates).map { it.absolutePath }
                val seenDirKeys = mutableSetOf<String>()
                val novelDirsByNorm = LinkedHashMap<String, MutableList<File>>()

                for (root in rootCandidates) {
                    val subdirs = (root.listFiles { f -> f.isDirectory } ?: emptyArray()).toMutableList()
                    val directFiles = (root.listFiles { f -> f.isFile && SafTreeScanner.isSupported(f.name) } ?: emptyArray())
                    if (directFiles.isNotEmpty()) {
                        subdirs.add(0, root)
                    }
                    for (sub in subdirs) {
                        if (sub.name.equals("archive", ignoreCase = true) || sub.name.startsWith(".")) continue
                        if (!seenDirKeys.add(FileIdentityDeduplicator.identityKey(sub))) continue
                        val normKey = NovelDeduplicator.normalizeForMatching(sub.name)
                        novelDirsByNorm.getOrPut(normKey) { mutableListOf() }.add(sub)
                    }
                }

                for ((normKey, dirs) in novelDirsByNorm) {
                    val sortedDirs = dirs.sortedBy { it.absolutePath.lowercase(Locale.ROOT) }
                    val combinedSig = sortedDirs.joinToString(";") { "${it.absolutePath}=${DirectoryFingerprint.computeLocal(it)}" }
                    val primaryDir = sortedDirs.first()
                    val dirTitle = primaryDir.name
                    val safeTitle = WebNovelDownloader.sanitizeFileName(dirTitle)
                    val novelId = "web_novel_${safeTitle}"
                    val dirPathSet = sortedDirs.map { it.absolutePath }.toSet()

                    val candidates = currentNovels.filter {
                        it.id == novelId ||
                            NovelDeduplicator.normalizeForMatching(it.title) == normKey ||
                            (it.rootTreeUri.isNotBlank() && it.rootTreeUri.removePrefix("file://") in dirPathSet) ||
                            (!it.isLooseRootFiles && it.subfolderPath in dirPathSet)
                    }
                    val existingDbNovel = candidates.firstOrNull { it.id == novelId }
                        ?: candidates.takeIf { it.size > 1 }?.firstOrNull {
                            val stored = LibraryStateManager.chaptersCache[it.id] ?: roomDelegate.loadChaptersForNovel(it.id)
                            StoredChapterMerger.hasChapterUnder(stored, dirPathSet.toList())
                        }
                        ?: candidates.firstOrNull()

                    if (!forceFullRescan &&
                        existingDbNovel != null &&
                        ScanSignatures.webPart(existingDbNovel.dirSignature) == combinedSig
                    ) {
                        skippedCount++
                        continue
                    }

                    val allFilesWithDisp = mutableListOf<Pair<File, String>>()
                    val seenFileKeys = mutableSetOf<String>()
                    for (dir in sortedDirs) {
                        val dirFiles = collectFilesRecursively(dir, dir)
                            .sortedWith { a, b -> NaturalOrderComparator.compare(a.second, b.second) }
                        for (pair in dirFiles) {
                            if (seenFileKeys.add(pair.first.name.lowercase(Locale.ROOT))) {
                                allFilesWithDisp.add(pair)
                            }
                        }
                    }

                    if (allFilesWithDisp.isEmpty()) continue

                    val actualNovelId = existingDbNovel?.id ?: novelId
                    val existingDbChapters = LibraryStateManager.chaptersCache[actualNovelId]
                        ?: roomDelegate.loadChaptersForNovel(actualNovelId)
                    val existingByUri = existingDbChapters.associateBy { it.fileUri }
                    val existingByTitle = existingDbChapters.associateBy { it.title }

                    var folderProgress: NovelFolderProgress? = null
                    for (dir in sortedDirs) {
                        val pFile = File(dir, ".progress.json")
                        if (pFile.exists() && pFile.isFile) {
                            val parsed = FolderProgressSync.readFolderProgress(context, dir.absolutePath, dir.name, null, json)
                            if (parsed != null && (folderProgress == null || parsed.lastUpdated > folderProgress.lastUpdated)) {
                                folderProgress = parsed
                            }
                        }
                    }
                    val progressByTitle = folderProgress?.chapters?.associateBy { it.title } ?: emptyMap()
                    val progressByFile = folderProgress?.chapters?.associateBy { it.fileName } ?: emptyMap()

                    val rawChapters = allFilesWithDisp.mapIndexed { index, (file, dispName) ->
                        val fTitle = dispName.substringBeforeLast('.')
                        val existing = existingByUri[file.absolutePath] ?: existingByTitle[fTitle] ?: existingByTitle[file.nameWithoutExtension]
                        val prog = progressByTitle[fTitle] ?: progressByTitle[file.nameWithoutExtension] ?: progressByFile[file.name]
                        Chapter(
                            id = existing?.id ?: NovelDeduplicator.generateCanonicalChapterId(actualNovelId, file.name),
                            novelId = actualNovelId,
                            title = fTitle,
                            fileUri = file.absolutePath,
                            orderIndex = prog?.orderIndex ?: existing?.orderIndex ?: index,
                            sizeBytes = file.length(),
                            lastReadParagraphIndex = maxOf(existing?.lastReadParagraphIndex ?: 0, prog?.lastReadParagraphIndex ?: 0),
                            lastScrollOffset = maxOf(existing?.lastScrollOffset ?: 0, prog?.lastScrollOffset ?: 0),
                            isCompleted = (existing?.isCompleted == true) || (prog?.isCompleted == true),
                            webSourceUrl = existing?.webSourceUrl
                        )
                    }
                    val chapters = StoredChapterMerger.merge(
                        scanned = NovelDeduplicator.deduplicateChapters(rawChapters),
                        stored = StoredChapterMerger.dropMissingFiles(existingDbChapters, rootPaths),
                        scannedRoots = sortedDirs.map { it.absolutePath }
                    )

                    val useFolderProgress = folderProgress != null && (existingDbNovel == null || folderProgress.lastUpdated > existingDbNovel.lastUpdated)
                    val targetChapterId = if (useFolderProgress) {
                        folderProgress.currentChapterId ?: existingDbNovel?.currentChapterId
                    } else {
                        existingDbNovel?.currentChapterId ?: folderProgress?.currentChapterId
                    }
                    val targetChapterTitle = if (useFolderProgress) folderProgress.currentChapterTitle.ifBlank { null } else null
                    val resolvedIndex = if (targetChapterId != null) {
                        val idx = chapters.indexOfFirst { it.id == targetChapterId }
                        if (idx >= 0) idx else (if (useFolderProgress) folderProgress.currentChapterIndex else existingDbNovel?.currentChapterIndex ?: folderProgress?.currentChapterIndex ?: 0)
                    } else if (!targetChapterTitle.isNullOrBlank()) {
                        val idx = chapters.indexOfFirst { it.title.equals(targetChapterTitle, ignoreCase = true) }
                        if (idx >= 0) idx else (folderProgress?.currentChapterIndex ?: existingDbNovel?.currentChapterIndex ?: 0)
                    } else {
                        if (useFolderProgress) folderProgress.currentChapterIndex else existingDbNovel?.currentChapterIndex ?: folderProgress?.currentChapterIndex ?: 0
                    }.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))

                    val storedOutside = existingDbNovel != null &&
                        StoredChapterMerger.isStoredOutside(existingDbNovel, existingDbChapters, rootPaths)
                    val base = existingDbNovel ?: Novel(id = actualNovelId, title = dirTitle, rootTreeUri = "", isWebNovel = true)
                    val located = if (storedOutside) base else base.copy(
                        rootTreeUri = primaryDir.absolutePath,
                        subfolderPath = primaryDir.absolutePath,
                        folderDocId = null,
                        isLooseRootFiles = false
                    )
                    val novel = located.copy(
                        chapterCount = chapters.size,
                        completedCount = chapters.count { it.isCompleted },
                        currentChapterIndex = resolvedIndex,
                        currentChapterId = chapters.getOrNull(resolvedIndex)?.id,
                        dirSignature = ScanSignatures.withWebPart(existingDbNovel?.dirSignature, combinedSig)
                    )
                    changedNovelsByNorm[normKey] = novel
                    changedChaptersByNovelId[novel.id] = chapters
                }

                val changedList = changedNovelsByNorm.values.toList()
                AppLogger.i(TAG, "Delta scan complete: ${changedList.size} changed, $skippedCount unchanged")

                if (changedList.isEmpty()) {
                    lastCompletedScanMs = System.currentTimeMillis()
                    completedScanEpoch++
                    return@withLock withTwinsJoined(currentNovels, 0)
                }

                // Step C: Lock and commit only changed novels with targeted diffing
                val (mergedNovels, lastActiveId) = LibraryStateManager.dbMutex.withLock {
                    val latestNovels = (LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly()).toMutableList()
                    for (scanned in changedList) {
                        val freshNovel = latestNovels.firstOrNull { it.id == scanned.id }
                        val (novel, chaps) = ScanCommitMerger.merge(
                            scanned = scanned,
                            scannedChapters = changedChaptersByNovelId[scanned.id] ?: emptyList(),
                            snapshotLastUpdated = currentNovels.firstOrNull { it.id == scanned.id }?.lastUpdated,
                            fresh = freshNovel,
                            freshChapters = LibraryStateManager.chaptersCache[scanned.id]
                                ?: roomDelegate.loadChaptersForNovel(scanned.id)
                        )
                        roomDelegate.saveNovelWithChaptersDiffed(novel, chaps)
                        LibraryStateManager.chaptersCache[novel.id] = chaps
                        val idx = latestNovels.indexOfFirst { it.id == novel.id }
                        if (idx >= 0) {
                            latestNovels[idx] = novel
                        } else {
                            latestNovels.add(novel)
                        }
                    }
                    LibraryStateManager.novelsCache = latestNovels
                    LibraryStateManager.cacheInitialized = true
                    LibraryStateManager.cachedDb = null
                    val activeId = LibraryStateManager.lastActiveNovelIdCache ?: roomDelegate.loadLastActiveNovelId()
                    Pair(latestNovels, activeId)
                }

                BackgroundPersistenceQueue.enqueueLibraryBackup(
                    context = context.applicationContext ?: context,
                    novels = mergedNovels,
                    lastActiveNovelId = lastActiveId
                )

                lastCompletedScanMs = System.currentTimeMillis()
                completedScanEpoch++
                withTwinsJoined(mergedNovels, changedList.size)
            }
        }
    }

    private suspend fun withTwinsJoined(novels: List<Novel>, changed: Int): Pair<List<Novel>, Int> {
        val joined = TwinNovelMerger.joinStored(context, roomDelegate)
        return Pair((joined ?: novels).filter { !it.isArchived }, if (joined != null) changed + 1 else changed)
    }

    suspend fun createAndLoadSampleNovel(): Novel = SampleNovelLoader.createAndLoadSampleNovel(context, roomDelegate)
}
