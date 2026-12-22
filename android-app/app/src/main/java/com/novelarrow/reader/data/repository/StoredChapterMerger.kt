package com.novelarrow.reader.data.repository

import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.util.FileSchemeUtils
import com.novelarrow.reader.data.util.NaturalOrderComparator
import com.novelarrow.reader.util.AppLogger
import java.io.File
import java.util.Locale

/**
 * One novel can have files in several places, like an imported folder plus downloads under the same title.
 * Each scanner sees only its own place, so its result is merged with the chapters stored from elsewhere.
 */
internal object StoredChapterMerger {

    private const val TAG = "StoredChapterMerger"

    /**
     * [scanned] plus every [stored] chapter outside all [scannedRoots], in natural title order.
     * A scanned chapter wins over a stored one with the same file or title and takes its id and progress.
     */
    fun merge(scanned: List<Chapter>, stored: List<Chapter>, scannedRoots: List<String>): List<Chapter> {
        val paths = PathKeys()
        val rootKeys = scannedRoots.map { paths.keyOfDirectory(it) }

        val seenPaths = mutableSetOf<String>()
        val seenTitles = mutableSetOf<String>()
        val uniqueScanned = scanned.filter { chapter ->
            val path = paths.keyOf(chapter.fileUri)
            val title = titleKey(chapter)
            if (path in seenPaths || title in seenTitles) {
                false
            } else {
                seenPaths.add(path)
                seenTitles.add(title)
                true
            }
        }
        val kept = stored.filter { chapter ->
            val path = paths.keyOf(chapter.fileUri)
            !isUnder(path, rootKeys) && seenPaths.add(path) && seenTitles.add(titleKey(chapter))
        }

        // A stored chapter is matched once: first by file, then by title.
        val storedByPath = stored.associateBy { paths.keyOf(it.fileUri) }
        val matchByPath = uniqueScanned.associateWith { storedByPath[paths.keyOf(it.fileUri)] }
        val takenIds = matchByPath.values.mapNotNullTo(mutableSetOf()) { it?.id }
        val storedByTitle = stored.filter { it.id !in takenIds }.associateBy(::titleKey)
        val matches = matchByPath.mapValues { (chapter, match) -> match ?: storedByTitle[titleKey(chapter)] }

        val usedIds = (kept + matches.values.filterNotNull()).mapTo(mutableSetOf()) { it.id }
        val updated = uniqueScanned.map { chapter ->
            val match = matches[chapter]
            if (match != null) {
                chapter.copy(
                    id = match.id,
                    lastReadParagraphIndex = maxOf(chapter.lastReadParagraphIndex, match.lastReadParagraphIndex),
                    lastScrollOffset = maxOf(chapter.lastScrollOffset, match.lastScrollOffset),
                    isCompleted = chapter.isCompleted || match.isCompleted,
                    webSourceUrl = chapter.webSourceUrl ?: match.webSourceUrl
                )
            } else {
                chapter.copy(id = unusedId(chapter.id, usedIds))
            }
        }

        return (updated + kept)
            .sortedWith { a, b -> NaturalOrderComparator.compare(a.title, b.title) }
            .mapIndexed { index, chapter -> chapter.copy(orderIndex = index) }
    }

    /** [stored] without the chapters under [roots] whose file is gone, for example with a deleted folder. */
    fun dropMissingFiles(stored: List<Chapter>, roots: List<String>): List<Chapter> {
        val paths = PathKeys()
        val rootKeys = roots.map { paths.keyOfDirectory(it) }
        return stored.filter { chapter ->
            !isUnder(paths.keyOf(chapter.fileUri), rootKeys) ||
                FileSchemeUtils.toLocalFile(chapter.fileUri)?.exists() == true
        }
    }

    fun hasChapterUnder(chapters: List<Chapter>, roots: List<String>): Boolean {
        val paths = PathKeys()
        val rootKeys = roots.map { paths.keyOfDirectory(it) }
        return chapters.any { isUnder(paths.keyOf(it.fileUri), rootKeys) }
    }

    /** True when the files of [novel] are not in any of [roots]. Decided by its chapters if it has no folder. */
    fun isStoredOutside(novel: Novel, chapters: List<Chapter>, roots: List<String>): Boolean {
        val paths = PathKeys()
        val rootKeys = roots.map { paths.keyOfDirectory(it) }
        fun isOutside(location: String) = isFileLocation(location) && !isUnder(paths.keyOf(location), rootKeys)

        val location = novel.subfolderPath?.takeIf { it.isNotBlank() } ?: novel.rootTreeUri
        return if (isFileLocation(location)) isOutside(location) else chapters.any { isOutside(it.fileUri) }
    }

    private fun isFileLocation(location: String) =
        location.startsWith("content://") || FileSchemeUtils.isLocalFilePath(location)

    private fun isUnder(pathKey: String, rootKeys: List<String>) =
        rootKeys.any { pathKey == it || pathKey.startsWith("$it/") }

    private fun titleKey(chapter: Chapter) = chapter.title.trim().lowercase(Locale.ROOT)

    private fun unusedId(id: String, usedIds: MutableSet<String>): String {
        if (usedIds.add(id)) return id
        return generateSequence(2) { it + 1 }.map { "${id}_$it" }.first { usedIds.add(it) }
    }

    /** Comparable form of paths, so `/sdcard/x` equals `/storage/emulated/0/x`. Resolves each folder once. */
    private class PathKeys {
        private val directories = mutableMapOf<String, String>()

        fun keyOfDirectory(uriOrPath: String): String {
            val dir = FileSchemeUtils.toLocalFile(uriOrPath) ?: return uriOrPath
            return directories.getOrPut(dir.path) {
                val canonical = try {
                    dir.canonicalPath
                } catch (e: Exception) {
                    AppLogger.w(TAG, "canonicalPath failed for ${dir.path}: ${e.message}", e)
                    dir.absolutePath
                }
                foldCase(canonical)
            }
        }

        fun keyOf(uriOrPath: String): String {
            val file = FileSchemeUtils.toLocalFile(uriOrPath) ?: return uriOrPath
            val parent = file.parent ?: return keyOfDirectory(uriOrPath)
            return foldCase("${keyOfDirectory(parent)}/${file.name}")
        }

        private fun foldCase(path: String) =
            if (path.startsWith("/storage/")) path.lowercase(Locale.ROOT) else path
    }
}

/**
 * `Novel.dirSignature` holds one part per scanner, so neither overwrites what the other compares with.
 * A part alone is stored as it is: the web part starts with an absolute path, the folder part never does.
 */
internal object ScanSignatures {
    private const val SEPARATOR = "##"

    fun folderPart(signature: String): String =
        if (signature.startsWith("/")) "" else signature.substringBefore(SEPARATOR)

    fun webPart(signature: String): String =
        if (signature.startsWith("/")) signature else signature.substringAfter(SEPARATOR, "")

    fun withFolderPart(signature: String?, folder: String): String = join(folder, webPart(signature.orEmpty()))

    fun withWebPart(signature: String?, web: String): String = join(folderPart(signature.orEmpty()), web)

    private fun join(folder: String, web: String): String = when {
        folder.isBlank() -> web
        web.isBlank() -> folder
        else -> "$folder$SEPARATOR$web"
    }
}
