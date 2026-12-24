package com.novelarrow.reader.playback

import android.app.Service
import android.content.Context
import com.novelarrow.reader.R
import com.novelarrow.reader.data.export.AudioExportEngine
import com.novelarrow.reader.data.export.FileFusionManager
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.playback.AudioExportService.Companion.DirectShareRequest
import com.novelarrow.reader.playback.AudioExportService.ExportState
import com.novelarrow.reader.util.AppText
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
            statusText = AppText.plural(R.plurals.playback_export_audio_starting, subChapters.size, subChapters.size),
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
                    AppText.get(R.string.playback_export_position, curChap, totChaps, curPara, totParas, pct)
                } else {
                    text
                }
                notifications.update(AppText.get(R.string.playback_export_audifying, novel.title), pct, notifText)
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
                title = AppText.get(R.string.playback_export_audio_done),
                content = AppText.plural(R.plurals.playback_export_saved, result.outputFiles.size, result.outputFiles.size, audioFormat.name),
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
            statusText = AppText.get(R.string.playback_export_text_running, audioFormat.name)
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
                notifications.update(AppText.get(R.string.playback_export_audifying, title), pct, statusText)
            }
        )

        if (file != null && file.exists()) {
            progressState.value = ExportState.Success(listOf(file))
            val mimeType = if (audioFormat == AudioExportEngine.AudioExportFormat.WAV) "audio/wav" else "audio/mpeg"
            if (directShare) {
                directShareEvent.tryEmit(DirectShareRequest(file, mimeType, title))
            }
            notifications.showCompletion(
                title = AppText.get(R.string.playback_export_text_done, audioFormat.name),
                content = AppText.get(R.string.playback_export_file_saved, file.name),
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
            statusText = AppText.plural(R.plurals.playback_export_fusing_chapters, chapters.size, chapters.size),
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
                    statusText = AppText.get(R.string.playback_export_fusing_chapter, cur, tot),
                    currentChapter = cur,
                    totalChapters = tot,
                    currentParagraph = 0,
                    totalParagraphs = 0
                )
                notifications.update(AppText.get(R.string.playback_export_fusing, novel.title), pct, AppText.get(R.string.playback_export_chapter_of, cur, tot))
            }
        )

        progressState.value = ExportState.Success(listOf(fused))
        val mime = when {
            fused.name.endsWith(".html") -> "text/html"
            fused.name.endsWith(".md") -> "text/markdown"
            else -> "text/plain"
        }
        notifications.showCompletion(
            title = AppText.get(R.string.playback_export_fusion_done),
            content = AppText.get(R.string.playback_export_file_ready, fused.name),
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
            statusText = AppText.plural(R.plurals.playback_export_zipping_chapters, chapters.size, chapters.size),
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
                    statusText = AppText.get(R.string.playback_export_zipping_chapter, cur, tot),
                    currentChapter = cur,
                    totalChapters = tot,
                    currentParagraph = 0,
                    totalParagraphs = 0
                )
                notifications.update(AppText.get(R.string.playback_export_zipping, novel.title), pct, AppText.get(R.string.playback_export_compressing, cur, tot))
            }
        )

        progressState.value = ExportState.Success(listOf(zipFile))
        notifications.showCompletion(
            title = AppText.get(R.string.playback_export_zip_done),
            content = AppText.get(R.string.playback_export_file_ready, zipFile.name),
            fileToShare = zipFile,
            mimeType = "application/zip"
        )
        service.stopSelf()
    }
}
