package com.novelarrow.reader.playback

import android.app.Service
import android.content.Context
import com.novelarrow.reader.data.export.AudioExportEngine
import com.novelarrow.reader.data.export.FileFusionManager
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.playback.AudioExportService.Companion.DirectShareRequest
import com.novelarrow.reader.playback.AudioExportService.ExportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** The work of [AudioExportService]. Each job reports its progress, shows the result and stops the service. */
internal class AudioExportJobs(
    private val service: Service,
    private val notifications: AudioExportNotifications,
    private val progressState: MutableStateFlow<ExportState>,
    private val directShareEvent: MutableSharedFlow<DirectShareRequest>,
    private val isCancelled: () -> Boolean
) {

    private val context: Context get() = service.applicationContext

    suspend fun exportNovel(
        novelId: String,
        startChap: Int,
        endChap: Int,
        splitMode: AudioExportEngine.SplitMode,
        maxMinutes: Int,
        speed: Float,
        audioFormat: AudioExportEngine.AudioExportFormat,
        directShare: Boolean
    ) {
        val libRepo = LibraryRepository(context)
        val settingsRepo = SettingsRepository(context)
        val novels = libRepo.getNovels()
        val novel = novels.firstOrNull { it.id == novelId } ?: return
        val allChapters = libRepo.getChapters(novel.id)
        val subChapters = allChapters.filterIndexed { idx, _ -> idx in startChap..endChap }

        if (subChapters.isEmpty()) {
            service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
            service.stopSelf()
            return
        }

        progressState.value = ExportState.Running(
            title = novel.title,
            percent = 0,
            statusText = "Starting audio synthesis (${subChapters.size} chapters)...",
            currentChapter = 1,
            totalChapters = subChapters.size,
            currentParagraph = 0,
            totalParagraphs = 0
        )

        val settings = withContext(Dispatchers.IO) { settingsRepo.getSettings() }
        val request = AudioExportEngine.ExportRequest(
            novel = novel,
            chapters = subChapters,
            splitMode = splitMode,
            maxMinutesPerFile = maxMinutes,
            speechRate = speed,
            voiceName = settings.selectedVoiceName,
            audioFormat = audioFormat,
            voiceNameFor = { text -> chooseVoiceName(text, settings.selectedVoiceName, settings) }
        )

        val result = AudioExportEngine.exportToMp3(
            context = context,
            request = request,
            libraryRepository = libRepo,
            settingsRepository = settingsRepo,
            onProgress = { curChap, totChaps, curPara, totParas, pct, text ->
                progressState.value = ExportState.Running(
                    title = novel.title,
                    percent = pct,
                    statusText = text,
                    currentChapter = curChap,
                    totalChapters = totChaps,
                    currentParagraph = curPara,
                    totalParagraphs = totParas
                )
                val notifText = if (totParas > 0) {
                    "Ch. $curChap/$totChaps • ¶ $curPara/$totParas ($pct%)"
                } else {
                    text
                }
                notifications.update("Audifying: ${novel.title}", pct, notifText)
            },
            isCancelled = isCancelled
        )

        if (!result.isCancelled && result.outputFiles.isNotEmpty()) {
            progressState.value = ExportState.Success(result.outputFiles)
            val mimeType = when {
                result.playlistFile != null -> "audio/x-mpegurl"
                audioFormat == AudioExportEngine.AudioExportFormat.WAV -> "audio/wav"
                else -> "audio/mpeg"
            }
            val fileToShare = result.playlistFile ?: result.outputFiles.first()
            if (directShare) {
                directShareEvent.tryEmit(DirectShareRequest(fileToShare, mimeType, novel.title))
            }
            notifications.showCompletion(
                title = "Audifying Complete!",
                content = "${result.outputFiles.size} ${audioFormat.name} file(s) saved to Downloads/BookReader",
                fileToShare = fileToShare,
                mimeType = mimeType
            )
        } else {
            progressState.value = ExportState.Idle
            service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        }
        service.stopSelf()
    }

    suspend fun exportText(
        title: String,
        text: String,
        speed: Float,
        audioFormat: AudioExportEngine.AudioExportFormat,
        directShare: Boolean
    ) {
        progressState.value = ExportState.Running(
            title = title,
            percent = 0,
            statusText = "Synthesizing text to ${audioFormat.name}..."
        )

        val settings = withContext(Dispatchers.IO) { SettingsRepository(context).getSettings() }

        val file = AudioExportEngine.synthesizeTextToMp3(
            context = context,
            title = title,
            text = text,
            speechRate = speed,
            voiceName = settings.selectedVoiceName,
            enginePackage = settings.selectedTtsEnginePackage,
            audioFormat = audioFormat,
            onProgress = { pct, statusText ->
                progressState.value = ExportState.Running(
                    title = title,
                    percent = pct,
                    statusText = statusText
                )
                notifications.update("Audifying: $title", pct, statusText)
            }
        )

        if (file != null && file.exists()) {
            progressState.value = ExportState.Success(listOf(file))
            val mimeType = if (audioFormat == AudioExportEngine.AudioExportFormat.WAV) "audio/wav" else "audio/mpeg"
            if (directShare) {
                directShareEvent.tryEmit(DirectShareRequest(file, mimeType, title))
            }
            notifications.showCompletion(
                title = "Text ${audioFormat.name} Created!",
                content = "${file.name} saved to Downloads/BookReader",
                fileToShare = file,
                mimeType = mimeType
            )
        } else {
            progressState.value = ExportState.Idle
            service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        }
        service.stopSelf()
    }

    suspend fun fuseNovel(novelId: String) {
        val libRepo = LibraryRepository(context)
        val novel = libRepo.getNovels().firstOrNull { it.id == novelId } ?: return
        val chapters = libRepo.getChapters(novel.id)

        progressState.value = ExportState.Running(
            title = novel.title,
            percent = 0,
            statusText = "Fusing ${chapters.size} chapters...",
            currentChapter = 1,
            totalChapters = chapters.size,
            currentParagraph = 0,
            totalParagraphs = 0
        )

        val fused = FileFusionManager.fuseChapters(
            context = context,
            novel = novel,
            chapters = chapters,
            libraryRepository = libRepo,
            onProgress = { cur, tot ->
                val pct = ((cur.toFloat() / tot.toFloat()) * 100).toInt()
                progressState.value = ExportState.Running(
                    title = novel.title,
                    percent = pct,
                    statusText = "Fusing Chapter $cur/$tot",
                    currentChapter = cur,
                    totalChapters = tot,
                    currentParagraph = 0,
                    totalParagraphs = 0
                )
                notifications.update("Fusing ${novel.title}", pct, "Chapter $cur of $tot")
            }
        )

        progressState.value = ExportState.Success(listOf(fused))
        val mime = when {
            fused.name.endsWith(".html") -> "text/html"
            fused.name.endsWith(".md") -> "text/markdown"
            else -> "text/plain"
        }
        notifications.showCompletion(
            title = "Fusion Complete!",
            content = "${fused.name} ready to share",
            fileToShare = fused,
            mimeType = mime
        )
        service.stopSelf()
    }

    suspend fun zipNovel(novelId: String) {
        val libRepo = LibraryRepository(context)
        val novel = libRepo.getNovels().firstOrNull { it.id == novelId } ?: return
        val chapters = libRepo.getChapters(novel.id)

        progressState.value = ExportState.Running(
            title = novel.title,
            percent = 0,
            statusText = "Zipping ${chapters.size} chapters...",
            currentChapter = 1,
            totalChapters = chapters.size,
            currentParagraph = 0,
            totalParagraphs = 0
        )

        val zipFile = FileFusionManager.zipNovelFolder(
            context = context,
            novel = novel,
            chapters = chapters,
            libraryRepository = libRepo,
            onProgress = { cur, tot ->
                val pct = ((cur.toFloat() / tot.toFloat()) * 100).toInt()
                progressState.value = ExportState.Running(
                    title = novel.title,
                    percent = pct,
                    statusText = "Compressing Chapter $cur/$tot",
                    currentChapter = cur,
                    totalChapters = tot,
                    currentParagraph = 0,
                    totalParagraphs = 0
                )
                notifications.update("Zipping ${novel.title}", pct, "Compressing $cur of $tot")
            }
        )

        progressState.value = ExportState.Success(listOf(zipFile))
        notifications.showCompletion(
            title = "Zip Complete!",
            content = "${zipFile.name} ready to share",
            fileToShare = zipFile,
            mimeType = "application/zip"
        )
        service.stopSelf()
    }
}
