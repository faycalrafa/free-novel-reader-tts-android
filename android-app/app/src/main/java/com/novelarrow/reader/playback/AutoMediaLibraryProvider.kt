package com.novelarrow.reader.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.novelarrow.reader.R
import com.novelarrow.reader.data.export.AudioFileItem
import com.novelarrow.reader.data.export.AudioFolderItem
import com.novelarrow.reader.data.export.AudioLibraryContent
import com.novelarrow.reader.data.export.AudioLibraryScanner
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.CancellationException
import java.io.IOException

class AutoMediaLibraryProvider(
    private val context: Context,
    private val libraryRepository: LibraryRepository = LibraryRepository(context),
    private val audioLibraryScanner: () -> AudioLibraryContent = { AudioLibraryScanner.scan(context) }
) {
    companion object {
        private const val TAG = "AutoMediaLibraryProvider"
        const val CHAPTER_CHUNK_SIZE = 100
    }

    fun getRootItem(): MediaItem = buildBrowsableItem(
        mediaId = AutoMediaIds.ROOT_ID,
        title = "BookReader",
        subtitle = null,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    )

    suspend fun getChildren(
        parentId: String,
        page: Int = 0,
        pageSize: Int = Int.MAX_VALUE
    ): List<MediaItem> {
        if (page < 0 || pageSize <= 0) return emptyList()
        return try {
            val items = when (val parsed = AutoMediaIds.parse(parentId)) {
                is ParsedAutoMediaId.Root -> listOf(
                    buildTabContinueItem(),
                    buildTabNovelsItem(),
                    buildTabAudioStudioItem()
                )
                is ParsedAutoMediaId.TabContinue -> buildContinueTabChildren()
                is ParsedAutoMediaId.TabNovels -> buildNovelsTabChildren()
                is ParsedAutoMediaId.Novel -> buildNovelChildren(parsed.novelId)
                is ParsedAutoMediaId.ChapterChunk -> buildChunkChildren(
                    parsed.novelId,
                    parsed.startIndex,
                    parsed.endIndex
                )
                is ParsedAutoMediaId.TabAudioStudio -> buildAudioStudioChildren()
                is ParsedAutoMediaId.AudioFolder -> buildAudioFolderChildren(parsed.folderName)
                is ParsedAutoMediaId.NovelContinue,
                is ParsedAutoMediaId.Chapter,
                is ParsedAutoMediaId.AudioFile -> emptyList()
                is ParsedAutoMediaId.Unknown -> {
                    AppLogger.w(TAG, "getChildren called with unknown mediaId: $parentId")
                    emptyList()
                }
            }
            paginate(items, page, pageSize)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to load children for '$parentId': ${e.message}", e)
            emptyList()
        }
    }

    suspend fun getItem(mediaId: String): MediaItem? {
        return try {
            when (val parsed = AutoMediaIds.parse(mediaId)) {
                is ParsedAutoMediaId.Root -> getRootItem()
                is ParsedAutoMediaId.TabContinue -> buildTabContinueItem()
                is ParsedAutoMediaId.TabNovels -> buildTabNovelsItem()
                is ParsedAutoMediaId.TabAudioStudio -> buildTabAudioStudioItem()
                is ParsedAutoMediaId.Novel -> libraryRepository.getNovel(parsed.novelId)
                    ?.let(::buildNovelItem)
                is ParsedAutoMediaId.NovelContinue -> libraryRepository.getNovel(parsed.novelId)
                    ?.let(::buildNovelContinueItem)
                is ParsedAutoMediaId.ChapterChunk -> {
                    val novel = libraryRepository.getNovel(parsed.novelId) ?: return null
                    if (novel.chapterCount <= 0 || parsed.startIndex >= novel.chapterCount) return null
                    val clampedEnd = minOf(parsed.endIndex, novel.chapterCount - 1)
                    buildChunkItem(novel.id, parsed.startIndex, clampedEnd)
                }
                is ParsedAutoMediaId.Chapter -> {
                    val novel = libraryRepository.getNovel(parsed.novelId) ?: return null
                    val chapter = libraryRepository.getChapters(parsed.novelId)
                        .find { it.id == parsed.chapterId } ?: return null
                    buildChapterItem(novel, chapter)
                }
                is ParsedAutoMediaId.AudioFolder -> scanAudioSafe().folders
                    .find { it.name == parsed.folderName }
                    ?.let(::buildAudioFolderItem)
                is ParsedAutoMediaId.AudioFile -> findAudioFileByPath(parsed.canonicalPath)
                is ParsedAutoMediaId.Unknown -> {
                    AppLogger.w(TAG, "getItem called with unknown mediaId: $mediaId")
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to load item '$mediaId': ${e.message}", e)
            null
        }
    }

    suspend fun search(
        query: String,
        page: Int = 0,
        pageSize: Int = Int.MAX_VALUE
    ): List<MediaItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || page < 0 || pageSize <= 0) return emptyList()
        return try {
            val novelMatches = libraryRepository.searchNovels(trimmed)
                .map(::buildContinueEntryItem)

            val novelLookup = mutableMapOf<String, Novel?>()
            val chapterMatches = libraryRepository.searchChapters(trimmed).mapNotNull { chapter ->
                val novel = novelLookup.getOrPut(chapter.novelId) {
                    libraryRepository.getNovel(chapter.novelId)
                }
                if (novel == null || novel.isArchived) null else buildChapterItem(novel, chapter)
            }

            val audioContent = scanAudioSafe()
            val standaloneMatches = audioContent.standaloneFiles
                .filter { it.name.contains(trimmed, ignoreCase = true) }
                .mapNotNull { buildAudioFileItem(it, AppText.get(R.string.reader_audio_studio)) }
            val folderFileMatches = audioContent.folders.flatMap { folder ->
                folder.files
                    .filter { it.name.contains(trimmed, ignoreCase = true) }
                    .mapNotNull { buildAudioFileItem(it, folder.name) }
            }

            paginate(novelMatches + chapterMatches + standaloneMatches + folderFileMatches, page, pageSize)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Search failed for query '$trimmed': ${e.message}", e)
            emptyList()
        }
    }

    suspend fun buildResumptionPlaylist(): List<MediaItem> {
        return try {
            val target = resolveLastActiveNovel() ?: return emptyList()
            listOf(buildContinueEntryItem(target))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to build resumption playlist: ${e.message}", e)
            emptyList()
        }
    }

    private suspend fun buildContinueTabChildren(): List<MediaItem> {
        val target = resolveLastActiveNovel() ?: return emptyList()
        return listOf(buildContinueEntryItem(target))
    }

    private suspend fun resolveLastActiveNovel(): Novel? {
        val activeNovels = libraryRepository.getNovels(includeArchived = false)
            .sortedByDescending { it.lastUpdated }
        if (activeNovels.isEmpty()) return null
        val lastActiveId = libraryRepository.getLastActiveNovelId()
        return activeNovels.find { it.id == lastActiveId } ?: activeNovels.first()
    }

    private suspend fun buildNovelsTabChildren(): List<MediaItem> =
        libraryRepository.getNovels(includeArchived = false)
            .sortedByDescending { it.lastUpdated }
            .map(::buildNovelItem)

    private suspend fun buildNovelChildren(novelId: String): List<MediaItem> {
        val novel = libraryRepository.getNovel(novelId) ?: return emptyList()
        if (novel.chapterCount <= 0) return emptyList()
        val continueItem = buildNovelContinueItem(novel)
        val bodyItems = if (novel.chapterCount <= CHAPTER_CHUNK_SIZE) {
            libraryRepository.getChapters(novel.id).map { chapter ->
                buildChapterItem(novel, chapter)
            }
        } else {
            buildChunkItems(novel.id, novel.chapterCount)
        }
        return listOf(continueItem) + bodyItems
    }

    private fun buildChunkItems(novelId: String, chapterCount: Int): List<MediaItem> {
        val chunks = mutableListOf<MediaItem>()
        var start = 0
        while (start < chapterCount) {
            val end = minOf(start + CHAPTER_CHUNK_SIZE - 1, chapterCount - 1)
            chunks.add(buildChunkItem(novelId, start, end))
            start += CHAPTER_CHUNK_SIZE
        }
        return chunks
    }

    private suspend fun buildChunkChildren(
        novelId: String,
        startIdx: Int,
        endIdx: Int
    ): List<MediaItem> {
        val novel = libraryRepository.getNovel(novelId) ?: return emptyList()
        val limit = endIdx - startIdx + 1
        if (limit <= 0) return emptyList()
        return libraryRepository.getChaptersRange(novelId, startIdx, limit)
            .map { chapter -> buildChapterItem(novel, chapter) }
    }

    private fun buildAudioStudioChildren(): List<MediaItem> {
        val audioContent = scanAudioSafe()
        val folderItems = audioContent.folders.map(::buildAudioFolderItem)
        val standaloneItems = audioContent.standaloneFiles.mapNotNull {
            buildAudioFileItem(it, AppText.get(R.string.reader_audio_studio))
        }
        return folderItems + standaloneItems
    }

    private fun buildAudioFolderChildren(folderName: String): List<MediaItem> {
        val folder = scanAudioSafe().folders.find { it.name == folderName } ?: return emptyList()
        return folder.files.mapNotNull { buildAudioFileItem(it, folder.name) }
    }

    private fun findAudioFileByPath(canonicalPath: String): MediaItem? {
        val audioContent = scanAudioSafe()
        audioContent.standaloneFiles.forEach { item ->
            if (safeCanonicalPath(item) == canonicalPath) {
                return buildAudioFileItem(item, AppText.get(R.string.reader_audio_studio))
            }
        }
        audioContent.folders.forEach { folder ->
            folder.files.forEach { item ->
                if (safeCanonicalPath(item) == canonicalPath) {
                    return buildAudioFileItem(item, folder.name)
                }
            }
        }
        AppLogger.w(TAG, "Audio file not found in scanned library: $canonicalPath")
        return null
    }

    private fun scanAudioSafe(): AudioLibraryContent = try {
        audioLibraryScanner()
    } catch (e: Exception) {
        AppLogger.w(TAG, "AudioLibraryScanner failed: ${e.message}", e)
        AudioLibraryContent()
    }

    private fun safeCanonicalPath(item: AudioFileItem): String? = try {
        item.file.canonicalPath
    } catch (e: IOException) {
        AppLogger.w(TAG, "Failed to resolve canonicalPath for '${item.file.path}': ${e.message}", e)
        null
    }

    private fun buildTabContinueItem(): MediaItem = buildBrowsableItem(
        mediaId = AutoMediaIds.TAB_CONTINUE,
        title = AppText.get(R.string.playback_auto_continue),
        subtitle = null,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    )

    private fun buildTabNovelsItem(): MediaItem = buildBrowsableItem(
        mediaId = AutoMediaIds.TAB_NOVELS,
        title = AppText.get(R.string.playback_auto_novels),
        subtitle = null,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS
    )

    private fun buildTabAudioStudioItem(): MediaItem = buildBrowsableItem(
        mediaId = AutoMediaIds.TAB_AUDIO_STUDIO,
        title = AppText.get(R.string.reader_audio_studio),
        subtitle = null,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    )

    private fun buildContinueEntryItem(novel: Novel): MediaItem = buildPlayableItem(
        mediaId = AutoMediaIds.novelContinueId(novel.id),
        title = AppText.get(R.string.playback_auto_continue_novel, novel.title),
        subtitle = formatChapterProgress(novel),
        albumTitle = novel.title,
        mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER
    )

    private fun buildNovelContinueItem(novel: Novel): MediaItem {
        val currentNum = currentChapterDisplayNumber(novel)
        return buildPlayableItem(
            mediaId = AutoMediaIds.novelContinueId(novel.id),
            title = AppText.get(R.string.playback_auto_continue_chapter, currentNum),
            subtitle = novel.title,
            albumTitle = novel.title,
            mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER
        )
    }

    private fun buildNovelItem(novel: Novel): MediaItem = buildBrowsableItem(
        mediaId = AutoMediaIds.novelId(novel.id),
        title = novel.title,
        subtitle = formatNovelSubtitle(novel),
        mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK
    )

    private fun buildChunkItem(novelId: String, startIdx: Int, endIdx: Int): MediaItem =
        buildBrowsableItem(
            mediaId = AutoMediaIds.chapterChunkId(novelId, startIdx, endIdx),
            title = AppText.get(R.string.playback_auto_chapter_range, startIdx + 1, endIdx + 1),
            subtitle = AppText.plural(R.plurals.playback_chapters, endIdx - startIdx + 1, endIdx - startIdx + 1),
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        )

    private fun buildChapterItem(novel: Novel, chapter: Chapter): MediaItem = buildPlayableItem(
        mediaId = AutoMediaIds.chapterId(novel.id, chapter.id),
        title = chapter.displayTitle,
        subtitle = novel.title,
        albumTitle = novel.title,
        mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER
    )

    private fun buildAudioFolderItem(folder: AudioFolderItem): MediaItem {
        return buildBrowsableItem(
            mediaId = AutoMediaIds.audioFolderId(folder.name),
            title = folder.name,
            subtitle = AppText.plural(R.plurals.studio_folder_info, folder.fileCount, folder.fileCount, folder.formattedSize),
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        )
    }

    private fun buildAudioFileItem(fileItem: AudioFileItem, albumTitle: String): MediaItem? {
        val canonicalPath = safeCanonicalPath(fileItem) ?: return null
        val metadata = MediaMetadata.Builder()
            .setTitle(fileItem.name)
            .setSubtitle(fileItem.formattedSize)
            .setAlbumTitle(albumTitle)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder()
            .setMediaId(AutoMediaIds.audioFileId(canonicalPath))
            .setUri(Uri.fromFile(fileItem.file))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildBrowsableItem(
        mediaId: String,
        title: String,
        subtitle: String?,
        mediaType: Int
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildPlayableItem(
        mediaId: String,
        title: String,
        subtitle: String?,
        albumTitle: String?,
        mediaType: Int
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAlbumTitle(albumTitle)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun currentChapterDisplayNumber(novel: Novel): Int =
        if (novel.chapterCount <= 0) 0 else (novel.currentChapterIndex + 1).coerceIn(1, novel.chapterCount)

    private fun formatChapterProgress(novel: Novel): String =
        if (novel.chapterCount <= 0) {
            AppText.get(R.string.playback_auto_no_chapters)
        } else {
            AppText.get(R.string.reader_chapter_short, currentChapterDisplayNumber(novel), novel.chapterCount)
        }

    private fun formatNovelSubtitle(novel: Novel): String {
        val count = novel.chapterCount
        if (count <= 0) return AppText.get(R.string.playback_auto_no_chapters)
        return AppText.plural(R.plurals.reader_novel_position, count, count, currentChapterDisplayNumber(novel))
    }

    private fun paginate(items: List<MediaItem>, page: Int, pageSize: Int): List<MediaItem> {
        val fromIndexLong = page.toLong() * pageSize.toLong()
        if (fromIndexLong >= items.size.toLong()) return emptyList()
        val fromIndex = fromIndexLong.toInt()
        val toIndex = minOf(fromIndexLong + pageSize.toLong(), items.size.toLong()).toInt()
        return items.subList(fromIndex, toIndex)
    }
}
