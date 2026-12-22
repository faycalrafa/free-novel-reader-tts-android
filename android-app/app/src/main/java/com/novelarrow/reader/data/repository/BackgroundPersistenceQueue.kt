package com.novelarrow.reader.data.repository

import android.content.Context
import com.novelarrow.reader.data.backup.BackupRestoreManager
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

internal object BackgroundPersistenceQueue {

    private const val TAG = "BgPersistenceQueue"
    private const val PROGRESS_DEBOUNCE_MS = 15_000L
    private const val BACKUP_DEBOUNCE_MS = 3000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val compactJson = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private data class ProgressWriteTask(
        val context: Context,
        val novel: Novel,
        val chapters: List<Chapter>,
        val progress: NovelFolderProgress?
    )

    private data class BackupWriteTask(
        val context: Context,
        val novels: List<Novel>,
        val lastActiveNovelId: String?
    )

    private val pendingProgress = ConcurrentHashMap<String, ProgressWriteTask>()
    private val progressJobs = ConcurrentHashMap<String, Job>()

    /** One write at a time, so an older state never replaces a newer one. */
    private val writeMutex = Mutex()

    private val backupLock = Any()
    @Volatile
    private var pendingBackup: BackupWriteTask? = null
    private var backupJob: Job? = null

    fun enqueueFolderProgress(
        context: Context,
        novel: Novel,
        chapters: List<Chapter>,
        progress: NovelFolderProgress? = null
    ) {
        val appContext = context.applicationContext ?: context
        pendingProgress[novel.id] = ProgressWriteTask(appContext, novel, chapters, progress)

        progressJobs.compute(novel.id) { key, existing ->
            if (existing != null && existing.isActive) {
                existing
            } else {
                scope.launch {
                    delay(PROGRESS_DEBOUNCE_MS)
                    // The task leaves the queue only inside the lock, so a flush neither loses nor overtakes it.
                    writeMutex.withLock {
                        progressJobs.remove(key)
                        pendingProgress.remove(key)?.let { writeProgressTask(it) }
                    }
                }
            }
        }
    }

    fun enqueueLibraryBackup(
        context: Context,
        novels: List<Novel>,
        lastActiveNovelId: String?
    ) {
        val appContext = context.applicationContext ?: context
        synchronized(backupLock) {
            pendingBackup = BackupWriteTask(appContext, novels, lastActiveNovelId)
            if (backupJob?.isActive != true) {
                backupJob = scope.launch {
                    delay(BACKUP_DEBOUNCE_MS)
                    val task = synchronized(backupLock) {
                        val current = pendingBackup
                        pendingBackup = null
                        backupJob = null
                        current
                    }
                    if (task != null) {
                        writeBackupTask(task)
                    }
                }
            }
        }
    }

    /** Writes everything pending now instead of at the end of the write interval. Returns at once. */
    fun requestFlush() {
        scope.launch { flushNow() }
    }

    internal suspend fun flushNow() {
        val activeProgressJobs = progressJobs.values.toList()
        progressJobs.clear()
        activeProgressJobs.forEach { it.cancel() }

        val progressKeys = pendingProgress.keys.toList()
        for (key in progressKeys) {
            writeMutex.withLock {
                pendingProgress.remove(key)?.let { writeProgressTask(it) }
            }
        }

        val taskToBackup = synchronized(backupLock) {
            backupJob?.cancel()
            backupJob = null
            val current = pendingBackup
            pendingBackup = null
            current
        }
        if (taskToBackup != null) {
            writeBackupTask(taskToBackup)
        }
    }

    internal suspend fun flushForTesting() {
        flushNow()
    }

    private fun writeProgressTask(task: ProgressWriteTask) {
        try {
            val progress = task.progress ?: buildFolderProgress(task.novel, task.chapters)
            FolderProgressSync.writeFolderProgress(
                context = task.context,
                folderUriOrPath = task.novel.subfolderPath ?: task.novel.rootTreeUri,
                novelTitle = task.novel.title,
                progress = progress,
                folderDocId = task.novel.folderDocId,
                json = compactJson,
                compactJson = compactJson,
                writeFallbackRoots = false
            )
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed writing debounced folder progress for '${task.novel.title}': ${e.message}", e)
        }
    }

    private suspend fun writeBackupTask(task: BackupWriteTask) {
        try {
            BackupRestoreManager.saveLibraryBackup(
                context = task.context,
                novels = task.novels,
                lastActiveNovelId = task.lastActiveNovelId,
                mirrorAllRoots = false
            )
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed writing debounced library backup: ${e.message}", e)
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
}
