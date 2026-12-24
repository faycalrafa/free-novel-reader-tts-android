package com.novelarrow.reader.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.util.FileSchemeUtils
import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.data.util.ProgressDebouncer
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

internal class RootDirectoryScanner(
    private val context: Context,
    private val roomDelegate: LibraryRoomDelegate,
    private val json: Json
) {

    private val TAG = "RootDirectoryScanner"

    suspend fun scanRootDirectoryInternal(
        treeUriStr: String,
        safTreeUri: Uri?,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit,
        forceFullRescan: Boolean = false
    ): List<Novel> = scanRootDirectoryWithDelta(
        treeUriStr = treeUriStr,
        safTreeUri = safTreeUri,
        onProgress = onProgress,
        forceFullRescan = forceFullRescan,
        activateFirst = true
    ).first

    internal suspend fun scanRootDirectoryWithDelta(
        treeUriStr: String,
        safTreeUri: Uri?,
        onProgress: (current: Int, total: Int, currentItemName: String) -> Unit,
        forceFullRescan: Boolean = false,
        activateFirst: Boolean = false
    ): Pair<List<Novel>, Int> = withContext(Dispatchers.IO) {
        var rootName = "Imported Folder"
        val debouncer = ProgressDebouncer(intervalMs = 80L, onProgress = onProgress)

        debouncer.report(0, 0, AppText.get(R.string.data_scan_inspecting))

        val currentNovels = LibraryStateManager.dbMutex.withLock {
            LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly().also {
                LibraryStateManager.novelsCache = it
                LibraryStateManager.cacheInitialized = true
            }
        }

        val subdirFilesMap = mutableMapOf<String, List<ScannedFileItem>>()
        val subdirSignatures = mutableMapOf<String, String>()
        val looseFiles = mutableListOf<ScannedFileItem>()
        var looseDirSignature = ""
        val safSubdirDocIds = mutableMapOf<String, String>()
        var rootDocId: String? = null
        var skippedCount = 0

        val isDirectLocal = FileSchemeUtils.isLocalFilePath(treeUriStr)
        val rootDir = if (isDirectLocal) FileSchemeUtils.toLocalFile(treeUriStr) else null
        val novelReaderRoots = TwinNovelMerger.novelReaderRoots(context, rootDir)

        if (isDirectLocal) {
            if (rootDir != null && rootDir.exists() && rootDir.isDirectory) {
                rootName = rootDir.name
                val children = rootDir.listFiles() ?: emptyArray()
                val directLoose = mutableListOf<ScannedFileItem>()
                for (child in children) {
                    if (child.name.startsWith(".")) continue
                    if (child.isDirectory) {
                        val sig = DirectoryFingerprint.computeLocal(child)
                        val existingSubNovel = currentNovels.firstOrNull {
                            it.subfolderPath == child.absolutePath ||
                                (it.rootTreeUri == treeUriStr && it.title == child.name)
                        }
                        if (existingSubNovel == null && ownerOf(child, currentNovels, novelReaderRoots) != null) {
                            skippedCount++
                            continue
                        }
                        if (!forceFullRescan &&
                            existingSubNovel != null &&
                            sig.isNotBlank() && ScanSignatures.folderPart(existingSubNovel.dirSignature) == sig &&
                            existingSubNovel.chapterCount > 0
                        ) {
                            skippedCount++
                            continue
                        }
                        val subFiles = mutableListOf<ScannedFileItem>()
                        SafTreeScanner.collectLocalFiles(child, subFiles)
                        if (subFiles.isNotEmpty()) {
                            subdirFilesMap[child.name] = subFiles
                            subdirSignatures[child.name] = sig
                        }
                    } else if (child.isFile && SafTreeScanner.isSupported(child.name)) {
                        directLoose.add(ScannedFileItem(child.absolutePath, child.name, child.length()))
                    }
                }
                if (directLoose.isNotEmpty()) {
                    looseDirSignature = computeFilesSignature(directLoose, rootDir)
                    val existingLoose = currentNovels.firstOrNull {
                        (it.isLooseRootFiles && it.rootTreeUri == treeUriStr) ||
                            (it.rootTreeUri == treeUriStr && (it.title == rootName || it.title == "$rootName (Chapters)"))
                    }
                    if (!forceFullRescan &&
                        existingLoose != null &&
                        looseDirSignature.isNotBlank() && ScanSignatures.folderPart(existingLoose.dirSignature) == looseDirSignature &&
                        existingLoose.chapterCount > 0
                    ) {
                        skippedCount++
                    } else {
                        looseFiles.addAll(directLoose)
                    }
                }
            }
        } else {
            val resolvedUri = safTreeUri ?: try {
                Uri.parse(treeUriStr)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed parsing treeUriStr $treeUriStr: ${e.message}", e)
                null
            }
            val rootDoc = resolvedUri?.let { uri ->
                try { DocumentFile.fromTreeUri(context, uri) } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed resolving rootDoc for $treeUriStr", e)
                    null
                }
            }
            if (rootDoc != null) {
                rootName = rootDoc.name ?: "Imported Folder"
            }

            var scannedViaSafContract = false
            rootDocId = resolvedUri?.let { uri ->
                try {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        DocumentsContract.getDocumentId(uri)
                    } else {
                        DocumentsContract.getTreeDocumentId(uri)
                    }
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Failed extracting rootDocId for $treeUriStr", e)
                    null
                }
            }

            val targetDocId = rootDocId
            if (targetDocId != null && resolvedUri != null) {
                try {
                    val (subdirs, files) = SafTreeScanner.querySafChildrenFast(context, resolvedUri, targetDocId)
                    if (subdirs.isNotEmpty() || files.isNotEmpty()) {
                        scannedViaSafContract = true
                        looseFiles.addAll(files)
                        for ((subDocId, subName) in subdirs) {
                            safSubdirDocIds[subName] = subDocId
                            val subFiles = mutableListOf<ScannedFileItem>()
                            SafTreeScanner.collectSafChildrenRecursivelyFast(context, resolvedUri, subDocId, subFiles)
                            if (subFiles.isNotEmpty()) {
                                subdirFilesMap[subName] = subFiles
                            }
                        }
                    }
                } catch (e: Exception) {
                    scannedViaSafContract = false
                }
            }

            if (!scannedViaSafContract && rootDoc != null && rootDoc.exists()) {
                val (subdirs, files) = SafTreeScanner.scanDocumentFileFallback(rootDoc)
                subdirFilesMap.putAll(subdirs)
                looseFiles.addAll(files)
            }
        }

        val totalFilesCount = looseFiles.size + subdirFilesMap.values.sumOf { it.size }
        var currentProgressIndex = 0
        val newNovels = mutableListOf<Novel>()
        val chaptersMap = mutableMapOf<String, List<Chapter>>()

        // 1. Process subdirectories as individual novel playlists
        for ((dirName, novelFiles) in subdirFilesMap) {
            val localNovelDir = if (!isDirectLocal) {
                ChapterImportStorageHelper.getNovelStorageDir(context, dirName)
            } else null

            // Copy to app route if source is external SAF
            val effectiveFiles: List<ScannedFileItem> = if (localNovelDir != null) {
                novelFiles.mapNotNull { item ->
                    val copied = ChapterImportStorageHelper.copyFileToNovelDir(
                        context = context,
                        sourceUriOrPath = item.uriStr,
                        targetDir = localNovelDir,
                        displayName = item.displayName,
                        sourceSizeBytes = item.sizeBytes
                    )
                    if (copied != null) {
                        ScannedFileItem(copied.absolutePath, item.displayName, copied.length())
                    } else null
                }
            } else {
                novelFiles
            }

            val subfolderPath = localNovelDir?.absolutePath ?: rootDir?.let { File(it, dirName).absolutePath }
            val effectiveRootUri = localNovelDir?.parentFile?.absolutePath ?: treeUriStr
            val folderDocId = if (localNovelDir != null) null else safSubdirDocIds[dirName]

            val existingDbNovel = currentNovels.firstOrNull {
                (folderDocId != null && it.folderDocId == folderDocId) ||
                (subfolderPath != null && it.subfolderPath == subfolderPath) ||
                (it.rootTreeUri == effectiveRootUri && it.title == dirName)
            }
            val novelId = existingDbNovel?.id ?: if (subfolderPath != null) {
                "folder_${Math.abs(subfolderPath.hashCode())}"
            } else if (folderDocId != null) {
                "saf_${Math.abs(folderDocId.hashCode())}"
            } else {
                UUID.randomUUID().toString()
            }
            val existingDbChapters = LibraryStateManager.chaptersCache[novelId]
                ?: roomDelegate.loadChaptersForNovel(novelId)

            val folderProgress = FolderProgressSync.readFolderProgress(
                context = context,
                folderUriOrPath = subfolderPath ?: treeUriStr,
                novelTitle = dirName,
                folderDocId = folderDocId,
                json = json
            )

            val scannedChapters = NovelDeduplicator.reconcileAndSortChapters(
                novelId = novelId,
                novelTitle = dirName,
                scannedFiles = effectiveFiles,
                existingChapters = existingDbChapters,
                folderProgress = folderProgress
            ) { _, _, name ->
                currentProgressIndex++
                debouncer.report(currentProgressIndex, totalFilesCount, name)
            }
            val chapters = StoredChapterMerger.merge(
                scanned = scannedChapters,
                stored = existingDbChapters,
                scannedRoots = listOf(subfolderPath ?: treeUriStr)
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

            val dirSig = when {
                isDirectLocal -> subdirSignatures[dirName] ?: rootDir?.let { DirectoryFingerprint.computeLocal(File(it, dirName)) } ?: ""
                else -> ""
            }
            val novel = Novel(
                id = novelId,
                title = existingDbNovel?.title ?: dirName,
                rootTreeUri = effectiveRootUri,
                chapterCount = chapters.size,
                completedCount = chapters.count { it.isCompleted },
                currentChapterIndex = resolvedIndex,
                subfolderPath = subfolderPath,
                folderDocId = folderDocId,
                isLooseRootFiles = false,
                currentChapterId = chapters.getOrNull(resolvedIndex)?.id,
                dirSignature = if (isDirectLocal) ScanSignatures.withFolderPart(existingDbNovel?.dirSignature, dirSig) else ""
            )

            newNovels.add(novel)
            chaptersMap[novelId] = chapters
        }

        // 2. Loose files in root folder
        if (looseFiles.isNotEmpty()) {
            val novelTitle = if (subdirFilesMap.isEmpty() && skippedCount == 0) rootName else "$rootName (Chapters)"
            val localNovelDir = if (!isDirectLocal) {
                ChapterImportStorageHelper.getNovelStorageDir(context, novelTitle)
            } else null

            val effectiveFiles: List<ScannedFileItem> = if (localNovelDir != null) {
                looseFiles.mapNotNull { item ->
                    val copied = ChapterImportStorageHelper.copyFileToNovelDir(
                        context = context,
                        sourceUriOrPath = item.uriStr,
                        targetDir = localNovelDir,
                        displayName = item.displayName,
                        sourceSizeBytes = item.sizeBytes
                    )
                    if (copied != null) {
                        ScannedFileItem(copied.absolutePath, item.displayName, copied.length())
                    } else null
                }
            } else {
                looseFiles
            }

            val subfolderPath = localNovelDir?.absolutePath ?: rootDir?.absolutePath
            val effectiveRootUri = localNovelDir?.absolutePath ?: treeUriStr
            val folderDocId = if (localNovelDir != null) null else rootDocId

            val existingDbNovel = currentNovels.firstOrNull {
                (it.isLooseRootFiles && it.rootTreeUri == effectiveRootUri) ||
                (it.rootTreeUri == effectiveRootUri && it.title == novelTitle)
            }
            val novelId = existingDbNovel?.id ?: if (subfolderPath != null) {
                "loose_${Math.abs(subfolderPath.hashCode())}"
            } else if (folderDocId != null) {
                "loose_saf_${Math.abs(folderDocId.hashCode())}"
            } else {
                UUID.randomUUID().toString()
            }
            val existingDbChapters = LibraryStateManager.chaptersCache[novelId]
                ?: roomDelegate.loadChaptersForNovel(novelId)

            val folderProgress = FolderProgressSync.readFolderProgress(
                context = context,
                folderUriOrPath = subfolderPath ?: treeUriStr,
                novelTitle = novelTitle,
                folderDocId = folderDocId,
                json = json
            )

            val scannedChapters = NovelDeduplicator.reconcileAndSortChapters(
                novelId = novelId,
                novelTitle = novelTitle,
                scannedFiles = effectiveFiles,
                existingChapters = existingDbChapters,
                folderProgress = folderProgress
            ) { _, _, name ->
                currentProgressIndex++
                debouncer.report(currentProgressIndex, totalFilesCount, name)
            }
            val chapters = StoredChapterMerger.merge(
                scanned = scannedChapters,
                stored = existingDbChapters,
                scannedRoots = listOf(subfolderPath ?: treeUriStr)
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

            val novel = Novel(
                id = novelId,
                title = existingDbNovel?.title ?: novelTitle,
                rootTreeUri = effectiveRootUri,
                chapterCount = chapters.size,
                completedCount = chapters.count { it.isCompleted },
                currentChapterIndex = resolvedIndex,
                subfolderPath = subfolderPath,
                folderDocId = folderDocId,
                isLooseRootFiles = true,
                currentChapterId = chapters.getOrNull(resolvedIndex)?.id,
                dirSignature = if (isDirectLocal) ScanSignatures.withFolderPart(existingDbNovel?.dirSignature, looseDirSignature) else ""
            )

            newNovels.add(novel)
            chaptersMap[novelId] = chapters
        }

        if (newNovels.isEmpty()) {
            AppLogger.i(TAG, "Root scan delta: 0 changed, $skippedCount unchanged for $treeUriStr")
            return@withContext Pair(currentNovels, 0)
        }

        debouncer.report(totalFilesCount, totalFilesCount, AppText.get(R.string.data_scan_saving))

        val (mergedNovels, activeId) = LibraryStateManager.dbMutex.withLock {
            val latestNovels = (LibraryStateManager.novelsCache ?: roomDelegate.loadNovelsOnly()).toMutableList()
            var firstId = newNovels.first().id
            for (scanned in newNovels) {
                val freshNovel = latestNovels.firstOrNull { it.id == scanned.id }
                // The scan of downloaded novels may have stored it in the meantime.
                val owner = if (freshNovel != null || scanned.isLooseRootFiles) null else {
                    scanned.subfolderPath?.let { ownerOf(File(it), latestNovels, novelReaderRoots) }
                }
                if (owner != null) {
                    if (firstId == scanned.id) firstId = owner.id
                    continue
                }
                val (novel, chaps) = ScanCommitMerger.merge(
                    scanned = scanned,
                    scannedChapters = chaptersMap[scanned.id] ?: emptyList(),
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
            val storedActive = if (LibraryStateManager.lastActiveLoaded) {
                LibraryStateManager.lastActiveNovelIdCache
            } else {
                roomDelegate.loadLastActiveNovelId()
            }
            val newLastActive = if (activateFirst || storedActive == null) firstId else storedActive
            if (newLastActive != storedActive) {
                roomDelegate.saveLastActiveNovelId(newLastActive)
            }
            LibraryStateManager.novelsCache = latestNovels
            LibraryStateManager.lastActiveNovelIdCache = newLastActive
            LibraryStateManager.lastActiveLoaded = true
            LibraryStateManager.cacheInitialized = true
            LibraryStateManager.cachedDb = null
            LibraryStateManager.notifyUpdate(LibraryUpdateEvent.LibraryChanged)
            Pair(latestNovels, newLastActive)
        }

        BackgroundPersistenceQueue.enqueueLibraryBackup(
            context = context.applicationContext ?: context,
            novels = mergedNovels,
            lastActiveNovelId = activeId
        )

        AppLogger.i(TAG, "Root scan delta: ${newNovels.size} changed, $skippedCount unchanged for $treeUriStr")
        Pair(mergedNovels, newNovels.size)
    }

    private suspend fun ownerOf(dir: File, novels: List<Novel>, novelReaderRoots: List<String>?): Novel? {
        if (novelReaderRoots == null) return null
        return TwinNovelMerger.findOwner(novels, dir, novelReaderRoots) {
            LibraryStateManager.chaptersCache[it] ?: roomDelegate.loadChaptersForNovel(it)
        }
    }

    private fun computeFilesSignature(files: List<ScannedFileItem>, rootDir: File?): String {
        return try {
            val sorted = files.sortedBy { it.displayName }
            var maxMod = 0L
            var nameHash = 17
            for (item in sorted) {
                nameHash = 31 * nameHash + item.displayName.hashCode()
                val mod = if (rootDir != null) File(item.uriStr).lastModified() else 0L
                if (mod > maxMod) maxMod = mod
            }
            "${sorted.size}|$maxMod|$nameHash"
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed computing loose files signature: ${e.message}", e)
            ""
        }
    }
}
