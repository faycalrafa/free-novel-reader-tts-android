package com.novelarrow.reader.data.export

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.parser.ChapterParser
import com.novelarrow.reader.data.parser.SentenceSplitter
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CompletableDeferred
import java.io.File
import java.util.UUID

/** Speaks chapters and text into WAV files, respecting all TTS rules: skips, content selector, pronunciation. */
internal object SpeechFileSynthesizer {

    private const val TAG = "SpeechFileSynthesizer"
    private const val MAX_TTS_CHUNK_LENGTH = 3500

    suspend fun synthesizeChapterToWav(
        context: Context,
        tts: TextToSpeech,
        chapter: Chapter,
        libraryRepository: LibraryRepository,
        voiceNameFor: (String) -> String?,
        settings: ReaderSettings,
        tempDir: File,
        isCancelled: () -> Boolean,
        onParagraphProgress: ((currentPara: Int, totalParas: Int) -> Unit)? = null
    ): File? {
        val rawContent = try {
            libraryRepository.readChapterContent(chapter)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error reading chapter content for '${chapter.title}': ${e.message}")
            return null
        }
        if (rawContent.isBlank()) return null

        // Parse paragraphs strictly obeying all user TTS rules
        val parsed = ChapterParser.parse(
            content = rawContent,
            fileName = chapter.title,
            contentSelector = settings.contentSelector,
            contentSelectorEnabled = settings.contentSelectorEnabled,
            pronunciationRules = settings.pronunciationRules,
            pronunciationRulesEnabled = settings.pronunciationRulesEnabled,
            skipWords = settings.skipWords,
            skipWordsEnabled = settings.skipWordsEnabled,
            headerSkipString = settings.headerSkipString,
            headerSkipEnabled = settings.headerSkipEnabled,
            footerSkipString = settings.footerSkipString,
            footerSkipEnabled = settings.footerSkipEnabled,
            headerSkipRules = settings.headerSkipRules,
            footerSkipRules = settings.footerSkipRules,
            folderPath = chapter.fileUri,
            novelUrl = chapter.webSourceUrl
        )
        if (parsed.isEmpty()) return null

        val chunkWavs = mutableListOf<File>()
        var chunkIndex = 0
        val voices = tts.voices.orEmpty().associateBy { it.name }
        val mainVoice = tts.voice
        var appliedVoice = mainVoice
        val totalParas = parsed.size

        for ((pIdx, p) in parsed.withIndex()) {
            if (isCancelled()) break
            onParagraphProgress?.invoke(pIdx + 1, totalParas)
            val textToSpeak = p.spokenText.ifBlank { p.rawText }
            if (textToSpeak.isBlank()) continue

            val voice = voices[voiceNameFor(textToSpeak)] ?: mainVoice
            if (voice != null && voice != appliedVoice) {
                if (tts.setVoice(voice) != TextToSpeech.SUCCESS) AppLogger.w(TAG, "Voice ${voice.name} was refused")
                appliedVoice = voice
            }

            val chunks = splitTextIntoSafeChunks(textToSpeak)
            for (chunk in chunks) {
                if (isCancelled()) break
                val chunkFile = File(tempDir, "chap_${chapter.id}_chunk_${chunkIndex++}.wav")
                val success = synthesizeChunkToFile(tts, chunk, chunkFile)
                if (success && chunkFile.exists() && chunkFile.length() > 44) {
                    chunkWavs.add(chunkFile)
                }
            }
        }

        if (chunkWavs.isEmpty()) return null

        val chapterWav = File(tempDir, "chapter_${AudioExportEngine.sanitizeFilename(chapter.title)}.wav")
        WavFiles.concatenate(chunkWavs, chapterWav)
        chunkWavs.forEach { it.delete() }
        return chapterWav
    }

    suspend fun synthesizeChunkToFile(tts: TextToSpeech, text: String, file: File): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val utteranceId = UUID.randomUUID().toString()

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId) deferred.complete(true)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId) {
                    AppLogger.w(TAG, "TTS synthesizeToFile error for utterance $id")
                    deferred.complete(false)
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId) {
                    AppLogger.w(TAG, "TTS synthesizeToFile errorCode: $errorCode")
                    deferred.complete(false)
                }
            }
        })

        val params = Bundle()
        val result = tts.synthesizeToFile(text, params, file, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            AppLogger.w(TAG, "tts.synthesizeToFile returned code: $result")
            return false
        }

        return deferred.await()
    }

    fun splitTextIntoSafeChunks(text: String): List<String> {
        if (text.length <= MAX_TTS_CHUNK_LENGTH) return listOf(text)

        val chunks = mutableListOf<String>()
        var remaining = text

        while (remaining.isNotEmpty()) {
            if (remaining.length <= MAX_TTS_CHUNK_LENGTH) {
                chunks.add(remaining)
                break
            }

            val window = remaining.substring(0, MAX_TTS_CHUNK_LENGTH)
            // Try to split at sentence delimiters or punctuation
            val ends = SentenceSplitter.sentenceEnds(window) + "\n;；"
            // A dot before a digit belongs to a number.
            val breakIdx = window.indices.lastOrNull {
                window[it] in ends && !(window[it] == '.' && remaining.getOrNull(it + 1)?.isDigit() == true)
            } ?: -1
            val clause = window.lastIndexOfAny(SentenceSplitter.CLAUSE_BREAKS.toCharArray())
            val splitAt = if (breakIdx > MAX_TTS_CHUNK_LENGTH / 2) {
                breakIdx + 1
            } else if (clause > MAX_TTS_CHUNK_LENGTH / 2) {
                clause + 1
            } else {
                val spaceIdx = window.lastIndexOf(' ')
                if (spaceIdx > MAX_TTS_CHUNK_LENGTH / 2) spaceIdx + 1 else MAX_TTS_CHUNK_LENGTH
            }

            chunks.add(remaining.substring(0, splitAt).trim())
            remaining = remaining.substring(splitAt).trim()
        }

        return chunks
    }
}
