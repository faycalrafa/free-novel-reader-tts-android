package com.novelarrow.reader.playback

import com.novelarrow.reader.util.AppLogger
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class ParsedAutoMediaId {
    object Root : ParsedAutoMediaId()
    object TabContinue : ParsedAutoMediaId()
    object TabNovels : ParsedAutoMediaId()
    object TabAudioStudio : ParsedAutoMediaId()
    data class Novel(val novelId: String) : ParsedAutoMediaId()
    data class NovelContinue(val novelId: String) : ParsedAutoMediaId()
    data class ChapterChunk(val novelId: String, val startIndex: Int, val endIndex: Int) : ParsedAutoMediaId()
    data class Chapter(val novelId: String, val chapterId: String) : ParsedAutoMediaId()
    data class AudioFolder(val folderName: String) : ParsedAutoMediaId()
    data class AudioFile(val canonicalPath: String) : ParsedAutoMediaId()
    data class Unknown(val rawId: String) : ParsedAutoMediaId()
}

object AutoMediaIds {
    private const val TAG = "AutoMediaIds"

    const val ROOT_ID = "root"
    const val TAB_CONTINUE = "tab_continue"
    const val TAB_NOVELS = "tab_novels"
    const val TAB_AUDIO_STUDIO = "tab_audio_studio"

    const val NOVEL_PREFIX = "novel:"
    const val NOVEL_CONTINUE_PREFIX = "novel_continue:"
    const val CHUNK_PREFIX = "chunk:"
    const val CHAPTER_PREFIX = "chapter:"
    const val AUDIO_FOLDER_PREFIX = "audio_folder:"
    const val AUDIO_FILE_PREFIX = "audio_file:"

    fun novelId(novelId: String): String = "$NOVEL_PREFIX${encode(novelId)}"

    fun novelContinueId(novelId: String): String = "$NOVEL_CONTINUE_PREFIX${encode(novelId)}"

    fun chapterChunkId(novelId: String, startIdx: Int, endIdx: Int): String =
        "$CHUNK_PREFIX${encode(novelId)}:$startIdx:$endIdx"

    fun chapterId(novelId: String, chapterId: String): String =
        "$CHAPTER_PREFIX${encode(novelId)}:${encode(chapterId)}"

    fun audioFolderId(folderName: String): String = "$AUDIO_FOLDER_PREFIX${encode(folderName)}"

    fun audioFileId(canonicalPath: String): String = "$AUDIO_FILE_PREFIX${encode(canonicalPath)}"

    fun parse(mediaId: String): ParsedAutoMediaId {
        if (mediaId.isBlank()) return ParsedAutoMediaId.Unknown(mediaId)
        return when {
            mediaId == ROOT_ID -> ParsedAutoMediaId.Root
            mediaId == TAB_CONTINUE -> ParsedAutoMediaId.TabContinue
            mediaId == TAB_NOVELS -> ParsedAutoMediaId.TabNovels
            mediaId == TAB_AUDIO_STUDIO -> ParsedAutoMediaId.TabAudioStudio
            mediaId.startsWith(NOVEL_CONTINUE_PREFIX) -> {
                val id = decode(mediaId.removePrefix(NOVEL_CONTINUE_PREFIX), mediaId)
                if (id.isNullOrBlank()) ParsedAutoMediaId.Unknown(mediaId)
                else ParsedAutoMediaId.NovelContinue(id)
            }
            mediaId.startsWith(NOVEL_PREFIX) -> {
                val id = decode(mediaId.removePrefix(NOVEL_PREFIX), mediaId)
                if (id.isNullOrBlank()) ParsedAutoMediaId.Unknown(mediaId)
                else ParsedAutoMediaId.Novel(id)
            }
            mediaId.startsWith(CHUNK_PREFIX) -> parseChunk(mediaId)
            mediaId.startsWith(CHAPTER_PREFIX) -> parseChapter(mediaId)
            mediaId.startsWith(AUDIO_FOLDER_PREFIX) -> {
                val name = decode(mediaId.removePrefix(AUDIO_FOLDER_PREFIX), mediaId)
                if (name.isNullOrBlank()) ParsedAutoMediaId.Unknown(mediaId)
                else ParsedAutoMediaId.AudioFolder(name)
            }
            mediaId.startsWith(AUDIO_FILE_PREFIX) -> {
                val path = decode(mediaId.removePrefix(AUDIO_FILE_PREFIX), mediaId)
                if (path.isNullOrBlank()) ParsedAutoMediaId.Unknown(mediaId)
                else ParsedAutoMediaId.AudioFile(path)
            }
            else -> ParsedAutoMediaId.Unknown(mediaId)
        }
    }

    private fun parseChunk(mediaId: String): ParsedAutoMediaId {
        val parts = mediaId.removePrefix(CHUNK_PREFIX).split(':')
        if (parts.size != 3) {
            AppLogger.w(TAG, "Malformed chunk mediaId: $mediaId")
            return ParsedAutoMediaId.Unknown(mediaId)
        }
        val novelId = decode(parts[0], mediaId) ?: return ParsedAutoMediaId.Unknown(mediaId)
        val startIdx = parts[1].toIntOrNull()
        val endIdx = parts[2].toIntOrNull()
        if (novelId.isBlank() || startIdx == null || endIdx == null || startIdx < 0 || endIdx < startIdx) {
            AppLogger.w(TAG, "Invalid chunk bounds in mediaId: $mediaId")
            return ParsedAutoMediaId.Unknown(mediaId)
        }
        return ParsedAutoMediaId.ChapterChunk(novelId, startIdx, endIdx)
    }

    private fun parseChapter(mediaId: String): ParsedAutoMediaId {
        val parts = mediaId.removePrefix(CHAPTER_PREFIX).split(':')
        if (parts.size != 2) {
            AppLogger.w(TAG, "Malformed chapter mediaId: $mediaId")
            return ParsedAutoMediaId.Unknown(mediaId)
        }
        val novelId = decode(parts[0], mediaId) ?: return ParsedAutoMediaId.Unknown(mediaId)
        val chapterId = decode(parts[1], mediaId) ?: return ParsedAutoMediaId.Unknown(mediaId)
        if (novelId.isBlank() || chapterId.isBlank()) {
            AppLogger.w(TAG, "Blank chapter identifier in mediaId: $mediaId")
            return ParsedAutoMediaId.Unknown(mediaId)
        }
        return ParsedAutoMediaId.Chapter(novelId, chapterId)
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun decode(encoded: String, rawId: String): String? = try {
        URLDecoder.decode(encoded, StandardCharsets.UTF_8.name())
    } catch (e: IllegalArgumentException) {
        AppLogger.w(TAG, "Failed to decode mediaId segment in '$rawId': ${e.message}", e)
        null
    }
}
