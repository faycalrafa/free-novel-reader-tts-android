package com.novelarrow.reader.data.export

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.speech.tts.TextToSpeech
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import de.sciss.jump3r.Main
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

typealias GranularProgressCallback = (
    currentChapter: Int,
    totalChapters: Int,
    currentParagraph: Int,
    totalParagraphs: Int,
    percent: Int,
    statusText: String
) -> Unit

/**
 * High-performance audio synthesis and MP3 conversion engine. Runs an export from chapters to files in Downloads:
 * [SpeechFileSynthesizer] speaks the chapters, [WavFiles] joins them and [Mp3Encoder] encodes the result.
 */
object AudioExportEngine {

    private const val TAG = "AudioExportEngine"

    fun calculateGranularProgress(
        currentChapter: Int,
        totalChapters: Int,
        currentParagraph: Int,
        totalParagraphs: Int
    ): Int {
        if (totalChapters <= 0 || currentChapter <= 0) return 0
        val safeChapter = currentChapter.coerceIn(1, totalChapters)
        val safeParaFraction = if (totalParagraphs > 0) {
            currentParagraph.coerceIn(0, totalParagraphs).toDouble() / totalParagraphs.toDouble()
        } else 0.0
        val completedUnits = (safeChapter - 1).toDouble() + safeParaFraction
        val progress = (completedUnits / totalChapters.toDouble()) * 100.0
        return (progress + 1e-9).toInt().coerceIn(0, 100)
    }

    enum class SplitMode {
        BY_CHAPTER,
        BY_MINUTES,
        SINGLE_FILE
    }

    enum class AudioExportFormat {
        MP3,
        WAV
    }

    data class ExportRequest(
        val novel: Novel,
        val chapters: List<Chapter>,
        val splitMode: SplitMode,
        val maxMinutesPerFile: Int = 30,
        val speechRate: Float = 1.0f,
        val speechPitch: Float = 1.0f,
        val voiceName: String? = null,
        val customTitle: String? = null,
        val audioFormat: AudioExportFormat = AudioExportFormat.MP3,
        /** The voice for a paragraph, so that mixed languages sound as in the reader. */
        val voiceNameFor: (String) -> String? = { voiceName }
    )

    data class ExportResult(
        val outputFiles: List<File>,
        val playlistFile: File? = null,
        val totalDurationSeconds: Long = 0,
        val isCancelled: Boolean = false
    )

    suspend fun exportToMp3(
        context: Context,
        request: ExportRequest,
        libraryRepository: LibraryRepository,
        settingsRepository: SettingsRepository,
        onProgress: GranularProgressCallback? = null,
        isCancelled: () -> Boolean = { false }
    ): ExportResult = withContext(Dispatchers.IO) {
        AppLogger.i(TAG, "Starting MP3 export for novel '${request.novel.title}' with ${request.chapters.size} chapters. SplitMode: ${request.splitMode}, Speed: ${request.speechRate}x")

        val settings = settingsRepository.getSettings()
        val tempDir = File(context.cacheDir, "audio_export_${UUID.randomUUID()}").apply { mkdirs() }
        val finalOutputFiles = mutableListOf<File>()

        var ttsEngine: TextToSpeech? = null
        val initDeferred = CompletableDeferred<Boolean>()

        withContext(Dispatchers.Main) {
            ttsEngine = TextToSpeech(context.applicationContext, { status ->
                initDeferred.complete(status == TextToSpeech.SUCCESS)
            }, settings.selectedTtsEnginePackage)
        }

        val initialized = initDeferred.await()
        if (!initialized || ttsEngine == null) {
            AppLogger.e(TAG, "Failed to initialize TextToSpeech for MP3 export")
            tempDir.deleteRecursively()
            return@withContext ExportResult(emptyList(), isCancelled = true)
        }

        val tts = ttsEngine
        try {
            // Apply speed and pitch
            tts.setSpeechRate(request.speechRate)
            tts.setPitch(request.speechPitch)

            // Apply voice if specified
            if (!request.voiceName.isNullOrBlank()) {
                val matchedVoice = tts.voices?.firstOrNull { it.name == request.voiceName }
                if (matchedVoice != null) {
                    tts.voice = matchedVoice
                }
            }

            val totalChapters = request.chapters.size
            val safeNovelTitle = sanitizeFilename(request.customTitle ?: request.novel.title)

            when (request.splitMode) {
                SplitMode.BY_CHAPTER -> {
                    // Export chapter by chapter
                    request.chapters.forEachIndexed { index, chapter ->
                        if (isCancelled()) {
                            AppLogger.i(TAG, "Export cancelled by user at chapter ${index + 1}")
                            return@forEachIndexed
                        }

                        val initialPct = calculateGranularProgress(index + 1, totalChapters, 0, 0)
                        onProgress?.invoke(index + 1, totalChapters, 0, 0, initialPct, AppText.get(R.string.data_export_chapter, index + 1, totalChapters, chapter.displayTitle))

                        val chapterWav = SpeechFileSynthesizer.synthesizeChapterToWav(
                            context = context,
                            tts = tts,
                            chapter = chapter,
                            libraryRepository = libraryRepository,
                            voiceNameFor = request.voiceNameFor,
                            settings = settings,
                            tempDir = tempDir,
                            isCancelled = isCancelled,
                            onParagraphProgress = { curPara, totalParas ->
                                val pct = calculateGranularProgress(index + 1, totalChapters, curPara, totalParas)
                                val status = AppText.get(R.string.data_export_paragraph, index + 1, totalChapters, curPara, totalParas, chapter.displayTitle)
                                onProgress?.invoke(index + 1, totalChapters, curPara, totalParas, pct, status)
                            }
                        )

                        if (chapterWav != null && chapterWav.exists() && chapterWav.length() > 44) {
                            if (request.audioFormat == AudioExportFormat.WAV) {
                                val wavName = String.format(Locale.US, "%s_Ch%03d_%s.wav", safeNovelTitle, index + 1, sanitizeFilename(chapter.displayTitle))
                                val wavFile = File(tempDir, wavName)
                                if (!chapterWav.renameTo(wavFile)) {
                                    chapterWav.copyTo(wavFile, overwrite = true)
                                    chapterWav.delete()
                                }
                                finalOutputFiles.add(saveToDownloadsDirectory(context, wavFile, safeNovelTitle))
                            } else {
                                val mp3Name = String.format(Locale.US, "%s_Ch%03d_%s.mp3", safeNovelTitle, index + 1, sanitizeFilename(chapter.displayTitle))
                                val mp3File = File(tempDir, mp3Name)
                                Mp3Encoder.encode(chapterWav, mp3File)
                                chapterWav.delete()

                                if (mp3File.exists()) {
                                    finalOutputFiles.add(saveToDownloadsDirectory(context, mp3File, safeNovelTitle))
                                }
                            }
                        }
                    }

                    // Create M3U playlist file
                    val playlistFile = if (finalOutputFiles.isNotEmpty()) {
                        createM3uPlaylist(context, safeNovelTitle, finalOutputFiles, safeNovelTitle)
                    } else null

                    ExportResult(finalOutputFiles, playlistFile, isCancelled = isCancelled())
                }

                SplitMode.SINGLE_FILE -> {
                    // Collect all chapters into a single WAV and encode or save
                    val chapterWavs = mutableListOf<File>()
                    request.chapters.forEachIndexed { index, chapter ->
                        if (isCancelled()) return@forEachIndexed
                        val rawInitialPct = calculateGranularProgress(index + 1, totalChapters, 0, 0)
                        val initialPct = ((rawInitialPct * 85) / 100).coerceIn(0, 85)
                        onProgress?.invoke(index + 1, totalChapters, 0, 0, initialPct, AppText.get(R.string.data_export_synthesizing_chapter, index + 1, totalChapters, chapter.displayTitle))

                        val chWav = SpeechFileSynthesizer.synthesizeChapterToWav(
                            context = context,
                            tts = tts,
                            chapter = chapter,
                            libraryRepository = libraryRepository,
                            voiceNameFor = request.voiceNameFor,
                            settings = settings,
                            tempDir = tempDir,
                            isCancelled = isCancelled,
                            onParagraphProgress = { curPara, totalParas ->
                                val rawPct = calculateGranularProgress(index + 1, totalChapters, curPara, totalParas)
                                val pct = ((rawPct * 85) / 100).coerceIn(0, 85)
                                val status = AppText.get(R.string.data_export_synthesizing_paragraph, index + 1, totalChapters, curPara, totalParas, chapter.displayTitle)
                                onProgress?.invoke(index + 1, totalChapters, curPara, totalParas, pct, status)
                            }
                        )
                        if (chWav != null && chWav.exists() && chWav.length() > 44) {
                            chapterWavs.add(chWav)
                        }
                    }

                    if (isCancelled() || chapterWavs.isEmpty()) {
                        return@withContext ExportResult(emptyList(), isCancelled = true)
                    }

                    onProgress?.invoke(totalChapters, totalChapters, 0, 0, 90, AppText.get(R.string.data_export_merging))
                    val combinedWav = File(tempDir, "${safeNovelTitle}_combined.wav")
                    WavFiles.concatenate(chapterWavs, combinedWav)
                    chapterWavs.forEach { it.delete() }

                    if (request.audioFormat == AudioExportFormat.WAV) {
                        val finalWav = File(tempDir, "${safeNovelTitle}.wav")
                        if (!combinedWav.renameTo(finalWav)) {
                            combinedWav.copyTo(finalWav, overwrite = true)
                            combinedWav.delete()
                        }
                        val exportedFile = saveToDownloadsDirectory(context, finalWav, safeNovelTitle)
                        onProgress?.invoke(totalChapters, totalChapters, 0, 0, 100, AppText.get(R.string.data_export_complete))
                        ExportResult(listOf(exportedFile), isCancelled = isCancelled())
                    } else {
                        onProgress?.invoke(totalChapters, totalChapters, 0, 0, 95, AppText.get(R.string.data_export_encoding))
                        val finalMp3 = File(tempDir, "${safeNovelTitle}.mp3")
                        Mp3Encoder.encode(combinedWav, finalMp3)
                        combinedWav.delete()

                        val exportedFile = saveToDownloadsDirectory(context, finalMp3, safeNovelTitle)
                        onProgress?.invoke(totalChapters, totalChapters, 0, 0, 100, AppText.get(R.string.data_export_complete))
                        ExportResult(listOf(exportedFile), isCancelled = isCancelled())
                    }
                }

                SplitMode.BY_MINUTES -> {
                    val targetMinutes = request.maxMinutesPerFile.coerceAtLeast(1)
                    var currentPartWavs = mutableListOf<File>()
                    var currentPartDurationSeconds = 0.0
                    val maxPartSeconds = targetMinutes * 60.0
                    var partNumber = 1

                    request.chapters.forEachIndexed { index, chapter ->
                        if (isCancelled()) return@forEachIndexed
                        val initialPct = calculateGranularProgress(index + 1, totalChapters, 0, 0)
                        onProgress?.invoke(index + 1, totalChapters, 0, 0, initialPct, AppText.get(R.string.data_export_chapter, index + 1, totalChapters, chapter.displayTitle))

                        val chWav = SpeechFileSynthesizer.synthesizeChapterToWav(
                            context = context,
                            tts = tts,
                            chapter = chapter,
                            libraryRepository = libraryRepository,
                            voiceNameFor = request.voiceNameFor,
                            settings = settings,
                            tempDir = tempDir,
                            isCancelled = isCancelled,
                            onParagraphProgress = { curPara, totalParas ->
                                val pct = calculateGranularProgress(index + 1, totalChapters, curPara, totalParas)
                                val status = AppText.get(R.string.data_export_paragraph, index + 1, totalChapters, curPara, totalParas, chapter.displayTitle)
                                onProgress?.invoke(index + 1, totalChapters, curPara, totalParas, pct, status)
                            }
                        )

                        if (chWav != null && chWav.exists() && chWav.length() > 44) {
                            val durationSec = WavFiles.durationSeconds(chWav)
                            if (currentPartDurationSeconds + durationSec > maxPartSeconds && currentPartWavs.isNotEmpty()) {
                                // Finalize current part
                                val partWav = File(tempDir, "${safeNovelTitle}_part${partNumber}.wav")
                                WavFiles.concatenate(currentPartWavs, partWav)
                                currentPartWavs.forEach { it.delete() }
                                currentPartWavs.clear()

                                if (request.audioFormat == AudioExportFormat.WAV) {
                                    val partFinalWav = File(tempDir, String.format(Locale.US, "%s_Part%02d.wav", safeNovelTitle, partNumber))
                                    if (!partWav.renameTo(partFinalWav)) {
                                        partWav.copyTo(partFinalWav, overwrite = true)
                                        partWav.delete()
                                    }
                                    finalOutputFiles.add(saveToDownloadsDirectory(context, partFinalWav, safeNovelTitle))
                                } else {
                                    val partMp3 = File(tempDir, String.format(Locale.US, "%s_Part%02d.mp3", safeNovelTitle, partNumber))
                                    Mp3Encoder.encode(partWav, partMp3)
                                    partWav.delete()

                                    if (partMp3.exists()) {
                                        finalOutputFiles.add(saveToDownloadsDirectory(context, partMp3, safeNovelTitle))
                                    }
                                }
                                partNumber++
                                currentPartDurationSeconds = 0.0
                            }

                            currentPartWavs.add(chWav)
                            currentPartDurationSeconds += durationSec
                        }
                    }

                    // Remaining part
                    if (currentPartWavs.isNotEmpty() && !isCancelled()) {
                        val partWav = File(tempDir, "${safeNovelTitle}_part${partNumber}.wav")
                        WavFiles.concatenate(currentPartWavs, partWav)
                        currentPartWavs.forEach { it.delete() }

                        if (request.audioFormat == AudioExportFormat.WAV) {
                            val partFinalWav = File(tempDir, String.format(Locale.US, "%s_Part%02d.wav", safeNovelTitle, partNumber))
                            if (!partWav.renameTo(partFinalWav)) {
                                partWav.copyTo(partFinalWav, overwrite = true)
                                partWav.delete()
                            }
                            finalOutputFiles.add(saveToDownloadsDirectory(context, partFinalWav, safeNovelTitle))
                        } else {
                            val partMp3 = File(tempDir, String.format(Locale.US, "%s_Part%02d.mp3", safeNovelTitle, partNumber))
                            Mp3Encoder.encode(partWav, partMp3)
                            partWav.delete()

                            if (partMp3.exists()) {
                                finalOutputFiles.add(saveToDownloadsDirectory(context, partMp3, safeNovelTitle))
                            }
                        }
                    }

                    val playlistFile = if (finalOutputFiles.isNotEmpty()) {
                        createM3uPlaylist(context, safeNovelTitle, finalOutputFiles, safeNovelTitle)
                    } else null

                    ExportResult(finalOutputFiles, playlistFile, isCancelled = isCancelled())
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                try {
                    tts.stop()
                    tts.shutdown()
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Error shutting down export TTS: ${e.message}")
                }
            }
            tempDir.deleteRecursively()
        }
    }

    suspend fun synthesizeTextToMp3(
        context: Context,
        title: String,
        text: String,
        speechRate: Float = 1.0f,
        speechPitch: Float = 1.0f,
        voiceName: String? = null,
        enginePackage: String? = null,
        audioFormat: AudioExportFormat = AudioExportFormat.WAV,
        onProgress: ((percent: Int, statusText: String) -> Unit)? = null
    ): File? = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "audio_export_${UUID.randomUUID()}").apply { mkdirs() }
        val initDeferred = CompletableDeferred<Boolean>()
        var ttsInstance: TextToSpeech? = null

        withContext(Dispatchers.Main) {
            ttsInstance = TextToSpeech(context.applicationContext, { status ->
                initDeferred.complete(status == TextToSpeech.SUCCESS)
            }, enginePackage)
        }

        val initialized = initDeferred.await()
        if (!initialized || ttsInstance == null) {
            tempDir.deleteRecursively()
            return@withContext null
        }

        val tts = ttsInstance
        try {
            tts.setSpeechRate(speechRate)
            tts.setPitch(speechPitch)
            if (!voiceName.isNullOrBlank()) {
                tts.voices?.firstOrNull { it.name == voiceName }?.let { tts.voice = it }
            }

            val chunks = splitTextIntoSafeChunks(text)
            val chunkWavs = mutableListOf<File>()

            chunks.forEachIndexed { idx, chunk ->
                val pct = ((idx.toFloat() / chunks.size.toFloat()) * 80).toInt()
                onProgress?.invoke(pct, AppText.get(R.string.data_export_chunk, idx + 1, chunks.size))

                val wav = File(tempDir, "chunk_$idx.wav")
                val success = SpeechFileSynthesizer.synthesizeChunkToFile(tts, chunk, wav)
                if (success && wav.exists() && wav.length() > 44) {
                    chunkWavs.add(wav)
                }
            }

            if (chunkWavs.isEmpty()) return@withContext null

            onProgress?.invoke(85, AppText.get(R.string.data_export_combining))
            val combinedWav = File(tempDir, "combined.wav")
            WavFiles.concatenate(chunkWavs, combinedWav)
            chunkWavs.forEach { it.delete() }

            val safeTitle = sanitizeFilename(title)
            if (audioFormat == AudioExportFormat.WAV) {
                val finalWav = File(tempDir, "${safeTitle}.wav")
                if (!combinedWav.renameTo(finalWav)) {
                    combinedWav.copyTo(finalWav, overwrite = true)
                    combinedWav.delete()
                }
                onProgress?.invoke(100, AppText.get(R.string.data_export_complete))
                saveToDownloadsDirectory(context, finalWav, subFolder = null)
            } else {
                onProgress?.invoke(90, AppText.get(R.string.data_export_encoding))
                val mp3File = File(tempDir, "${safeTitle}.mp3")
                Mp3Encoder.encode(combinedWav, mp3File)
                combinedWav.delete()

                saveToDownloadsDirectory(context, mp3File, subFolder = null)
            }
        } finally {
            withContext(Dispatchers.Main) {
                try {
                    tts.stop()
                    tts.shutdown()
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Error shutting down text synthesis TTS: ${e.message}", e)
                }
            }
            tempDir.deleteRecursively()
        }
    }

    private fun createM3uPlaylist(context: Context, novelTitle: String, mp3Files: List<File>, subFolder: String? = null): File {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val baseDir = File(downloadsDir, "BookReader")
        val targetDir = if (!subFolder.isNullOrBlank()) {
            File(baseDir, sanitizeFilename(subFolder)).apply { mkdirs() }
        } else {
            baseDir.apply { mkdirs() }
        }
        val m3uFile = File(targetDir, "${sanitizeFilename(novelTitle)}_playlist.m3u")
        m3uFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("#EXTM3U\n")
            mp3Files.forEach { file ->
                writer.write("#EXTINF:-1,${file.nameWithoutExtension}\n")
                writer.write("${file.name}\n")
            }
        }
        MediaScannerConnection.scanFile(context, arrayOf(m3uFile.absolutePath), null, null)
        return m3uFile
    }

    fun saveToDownloadsDirectory(context: Context, file: File, subFolder: String? = null): File {
        return try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val baseDir = File(downloadsDir, "BookReader")
            val targetDir = if (!subFolder.isNullOrBlank()) {
                File(baseDir, sanitizeFilename(subFolder)).apply { mkdirs() }
            } else {
                baseDir.apply { mkdirs() }
            }
            val destFile = File(targetDir, file.name)
            file.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), null, null)
            AppLogger.i(TAG, "Saved MP3 file to public Downloads: ${destFile.absolutePath}")
            destFile
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed saving to public Downloads: ${e.message}", e)
            file
        }
    }

    fun concatenateWavFiles(wavFiles: List<File>, outputFile: File) = WavFiles.concatenate(wavFiles, outputFile)

    fun splitTextIntoSafeChunks(text: String): List<String> = SpeechFileSynthesizer.splitTextIntoSafeChunks(text)

    fun sanitizeFilename(name: String): String = FileFusionManager.safeFileName(name, "bookreader_audio")
}
