package com.novelarrow.reader.data.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.importer.BookImporter
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** A novel in the download folders is one entry, also when the public NovelReader folder is linked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TwinNovelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val own get() = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NovelReader")
    private val public
        get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "novelreader")
    private lateinit var repository: LibraryRepository

    @Before
    fun setUp() {
        deleteFiles()
        restart()
    }

    @After
    fun tearDown() {
        deleteFiles()
        LibraryRepository.clearCacheForTesting()
    }

    private fun deleteFiles() {
        for (dir in listOf(own, public, File(context.filesDir, "NovelReader"))) dir.deleteRecursively()
    }

    private fun restart() {
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
    }

    private fun writeChapters(dir: File, count: Int): File {
        dir.mkdirs()
        for (i in 1..count) File(dir, "Chapter $i.txt").writeText("Text of chapter $i")
        return dir
    }

    private fun novels() = runBlocking { repository.getNovels(includeArchived = true) }

    private fun chapters(novel: Novel) = runBlocking { repository.getChapters(novel.id) }

    private fun novel(id: String, dir: File, root: String, updated: Long, chapters: List<Chapter>, current: Int) = Novel(
        id = id, title = "Mill", rootTreeUri = root, subfolderPath = dir.path, lastUpdated = updated,
        chapterCount = chapters.size, currentChapterIndex = current, currentChapterId = chapters[current].id,
        isWebNovel = id.startsWith("web_novel_")
    )

    private fun chapterList(novelId: String, dir: File, count: Int) = List(count) {
        Chapter("${novelId}_${it + 1}", novelId, "Chapter ${it + 1}", File(dir, "Chapter ${it + 1}.txt").path, it)
    }

    /** What 5.2 stored: the web entry reads chapter 1, the folder entry chapter 3. */
    private fun oldPair(folderUpdated: Long, webUpdated: Long, webCount: Int = 3, folderCount: Int = 3): LibraryDatabase {
        val ownDir = writeChapters(File(own, "Mill"), webCount)
        val publicDir = writeChapters(File(public, "Mill"), folderCount)
        val folderId = "folder_${Math.abs(publicDir.path.hashCode())}"
        val web = chapterList("web_novel_Mill", ownDir, webCount).toMutableList()
        val folder = chapterList(folderId, publicDir, folderCount).toMutableList()
        web[0] = web[0].copy(lastReadParagraphIndex = 9, lastScrollOffset = 2)
        folder[0] = folder[0].copy(lastReadParagraphIndex = 4, lastScrollOffset = 8, isCompleted = true)
        folder[2] = folder[2].copy(lastReadParagraphIndex = 6)
        return LibraryDatabase(
            novels = listOf(
                novel("web_novel_Mill", ownDir, ownDir.path, webUpdated, web, 0),
                novel(folderId, publicDir, Uri.fromFile(public).toString(), folderUpdated, folder, 2)
            ),
            chapters = mapOf("web_novel_Mill" to web, folderId to folder)
        )
    }

    private fun store(db: LibraryDatabase) = runBlocking {
        LibraryStateManager.dbMutex.withLock { LibraryStateManager.saveDatabaseLocked(LibraryRoomDelegate(context), db) }
        restart()
    }

    @Test
    fun importedBookStaysOneEntryWithThePublicRootLinked() = runBlocking {
        writeChapters(File(public, "Old"), 2)
        repository.scanRootDirectory(Uri.fromFile(public))
        val uri = Uri.parse("content://books/mill.txt")
        val text = (1..3).joinToString("\n\n") { "Chapter $it\n\nThe miller counted sack $it.\n\nThen he slept." }
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { text.byteInputStream() }
        val imported = BookImporter(context).import(uri, "The Mill.txt", "text/plain").novels.single()
        File(own, "The Mill").copyRecursively(File(public, "The Mill"), overwrite = true)

        repository.refreshAllLinkedFolders()
        repository.scanRootDirectory(Uri.fromFile(public))
        for (force in listOf(false, true)) {
            repository.refreshEntireLibrary(forceFullRescan = force)
            repository.scanRootDirectory(Uri.fromFile(public))
            restart()
            assertEquals(listOf("Old", "The Mill"), novels().map { it.title }.sorted())
            assertEquals(imported.id, novels().single { it.title == "The Mill" }.id)
            assertEquals(3, chapters(imported).size)
        }
    }

    @Test
    fun publicFolderScannedFirstIsNotStoredAgain() = runBlocking {
        writeChapters(File(public, "Mill"), 2)
        repository.scanRootDirectory(Uri.fromFile(public))
        val id = novels().single().id
        repository.updateNovelTitle(id, "My title")
        repeat(2) {
            repository.refreshEntireLibrary()
            repository.scanRootDirectory(Uri.fromFile(public))
            restart()
            assertEquals(id to "My title", novels().single().let { it.id to it.title })
        }
    }

    @Test
    fun oldPairIsJoinedWithTheProgressOfBoth() = runBlocking {
        val pair = oldPair(folderUpdated = 200, webUpdated = 100, webCount = 4)
        val folderId = pair.novels[1].id
        store(pair)

        repository.refreshEntireLibrary()
        repeat(2) {
            restart()
            val novel = novels().single()
            val chapters = chapters(novel)
            assertEquals(folderId, novel.id)
            assertEquals("${folderId}_3", novel.currentChapterId)
            assertEquals(2, novel.currentChapterIndex)
            assertEquals(4 to 1, novel.chapterCount to novel.completedCount)
            assertEquals((1..4).map { "Chapter $it" }, chapters.map { it.title })
            assertEquals(listOf(9, 0, 6, 0), chapters.map { it.lastReadParagraphIndex })
            assertEquals(2, chapters[0].lastScrollOffset)
            assertTrue(chapters[0].isCompleted)
            assertTrue(chapters.all { it.novelId == folderId && File(it.fileUri).exists() })
            repository.refreshEntireLibrary(forceFullRescan = true)
        }
        assertEquals(3, File(public, "Mill").listFiles().orEmpty().count { it.extension == "txt" })
        assertEquals(4, File(own, "Mill").listFiles().orEmpty().count { it.extension == "txt" })
    }

    @Test
    fun activeWebEntryIsKeptAlthoughTheFolderIsNewer() = runBlocking {
        val pair = oldPair(folderUpdated = 200, webUpdated = 100)
        assertActiveIsKept(pair, activeId = "web_novel_Mill", currentChapter = 1)
    }

    @Test
    fun activeFolderEntryIsKeptAlthoughTheWebIsNewer() = runBlocking {
        val pair = oldPair(folderUpdated = 100, webUpdated = 200)
        assertActiveIsKept(pair, activeId = pair.novels[1].id, currentChapter = 3)
    }

    private suspend fun assertActiveIsKept(pair: LibraryDatabase, activeId: String, currentChapter: Int) {
        store(pair.copy(lastActiveNovelId = activeId))
        repository.scanDownloadedWebNovels()
        restart()
        val novel = novels().single()
        assertEquals(activeId, novel.id)
        assertEquals(activeId, repository.getLastActiveNovelId())
        assertEquals("${activeId}_$currentChapter", novel.currentChapterId)
        assertEquals(listOf(9, 0, 6), chapters(novel).map { it.lastReadParagraphIndex })
        assertFalse(novel.isArchived)
    }

    @Test
    fun sameTitleFolderElsewhereStays() = runBlocking {
        val elsewhere = tempFolder.newFolder("books")
        writeChapters(File(elsewhere, "Mill"), 2)
        val other = repository.scanRootDirectory(elsewhere.path).single()
        repository.updateChapterProgress(other.id, 1, 5, 0, isCompleted = false)
        val stored = repository.getNovel(other.id)!!
        val otherChapters = repository.getChapters(other.id)
        val pair = oldPair(folderUpdated = 100, webUpdated = 200)
        store(pair.copy(novels = pair.novels + stored, chapters = pair.chapters + (other.id to otherChapters)))

        repeat(2) {
            repository.refreshEntireLibrary(forceFullRescan = true)
            restart()
            assertEquals(setOf("web_novel_Mill", other.id), novels().map { it.id }.toSet())
            assertEquals(otherChapters, chapters(stored))
        }
    }

    @Test
    fun pairWithAChapterOfItsOwnIsLeft() {
        val db = oldPair(folderUpdated = 200, webUpdated = 100, webCount = 3, folderCount = 4)
        assertEquals(db, TwinNovelMerger.joinPairs(db) { it.startsWith("file:") })
        val (web, folder) = db.novels
        assertNull(TwinNovelMerger.merge(folder, emptyList(), web, db.chapters.getValue(web.id)))
    }

    @Test
    fun joinedNovelIsArchivedOnlyWhenBothAre() {
        val db = oldPair(folderUpdated = 200, webUpdated = 100)
        fun joined(web: Boolean, folder: Boolean) = TwinNovelMerger.joinPairs(
            db.copy(novels = listOf(db.novels[0].copy(isArchived = web), db.novels[1].copy(isArchived = folder)))
        ) { it.startsWith("file:") }.novels.single().isArchived
        assertFalse(joined(web = true, folder = false))
        assertFalse(joined(web = false, folder = true))
        assertTrue(joined(web = true, folder = true))
    }
}
