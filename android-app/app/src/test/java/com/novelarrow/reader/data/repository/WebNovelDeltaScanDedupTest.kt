package com.novelarrow.reader.data.repository

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WebNovelDeltaScanDedupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var root1: File
    private lateinit var root2: File
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        root1 = File(context.filesDir, "NovelReader").apply {
            deleteRecursively()
            mkdirs()
        }
        val extDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
        root2 = File(extDownloads, "NovelReader").apply {
            deleteRecursively()
            mkdirs()
        }
        LibraryStateManager.novelsCache = null
        LibraryStateManager.chaptersCache.clear()
        LibraryStateManager.cacheInitialized = false
        LibraryStateManager.cachedDb = null
    }

    @After
    fun tearDown() {
        root1.deleteRecursively()
        root2.deleteRecursively()
    }

    @Test
    fun fileIdentityDeduplicator_deduplicatesSymlinksAndDuplicates() {
        val realDir = tempFolder.newFolder("realNovelRoot")
        val linkPath = File(tempFolder.root, "linkNovelRoot").toPath()
        Files.createSymbolicLink(linkPath, realDir.toPath())

        val dedupedReal = FileIdentityDeduplicator.deduplicateDirectories(
            listOf(realDir, linkPath.toFile(), realDir)
        )
        assertEquals(1, dedupedReal.size)

        val lowerCase = File("/storage/emulated/0/Download/novelreader")
        val mixedCase = File("/storage/emulated/0/Download/NovelReader")
        val dedupedCase = FileIdentityDeduplicator.deduplicateDirectories(
            listOf(lowerCase, mixedCase)
        )
        assertEquals(1, dedupedCase.size)
    }

    @Test
    fun scanDownloadedWebNovelsWithDelta_skipsUnchangedMultiRootNovel() = runBlocking {
        val novelDir1 = File(root1, "MultiRootSaga").apply { mkdirs() }
        val novelDir2 = File(root2, "MultiRootSaga").apply { mkdirs() }
        File(novelDir1, "Chapter 1.txt").writeText("Hello from root 1")
        File(novelDir2, "Chapter 2.txt").writeText("Hello from root 2")

        val handler = WebNovelDownloadHandler(context, LibraryRoomDelegate(context), json)

        val (firstNovels, firstChanged) = handler.scanDownloadedWebNovelsWithDelta(forceFullRescan = false)
        assertEquals(1, firstChanged)
        val firstNovel = firstNovels.first { it.title.equals("MultiRootSaga", ignoreCase = true) }
        assertEquals(2, firstNovel.chapterCount)

        val (_, secondChanged) = handler.scanDownloadedWebNovelsWithDelta(forceFullRescan = false)
        assertEquals(0, secondChanged)

        File(novelDir2, "Chapter 3.txt").writeText("New chapter in root 2")
        val (thirdNovels, thirdChanged) = handler.scanDownloadedWebNovelsWithDelta(forceFullRescan = false)
        assertEquals(1, thirdChanged)
        val thirdNovel = thirdNovels.first { it.title.equals("MultiRootSaga", ignoreCase = true) }
        assertEquals(3, thirdNovel.chapterCount)
    }

    @Test
    fun scanDownloadedWebNovelsWithDelta_coalescesConcurrentNonForcedScans() = runBlocking {
        val novelDir = File(root1, "ConcurrentNovel").apply { mkdirs() }
        File(novelDir, "Chapter 1.txt").writeText("Concurrent scan chapter 1")

        val handler = WebNovelDownloadHandler(context, LibraryRoomDelegate(context), json)

        val d1 = async(Dispatchers.IO) { handler.scanDownloadedWebNovelsWithDelta(forceFullRescan = false) }
        val d2 = async(Dispatchers.IO) { handler.scanDownloadedWebNovelsWithDelta(forceFullRescan = false) }
        val r1 = d1.await()
        val r2 = d2.await()

        val zeroCount = listOf(r1.second, r2.second).count { it == 0 }
        assertTrue("Expected at least one coalesced scan returning 0 changes, got (${r1.second}, ${r2.second})", zeroCount >= 1)
        assertEquals(1, r1.second + r2.second)
    }
}
