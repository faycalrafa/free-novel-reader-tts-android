package com.novelarrow.reader.data.repository

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DirectoryFingerprintTest {

    private lateinit var context: Context
    private lateinit var repository: LibraryRepository
    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LibraryRepository.clearCacheForTesting()
        repository = LibraryRepository(context)
        tempRoot = File(context.cacheDir, "fp_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
        val extRoot = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, "NovelReader") }
        extRoot?.deleteRecursively()
        File(context.filesDir, "NovelReader").deleteRecursively()
        LibraryRepository.clearCacheForTesting()
    }

    @Test
    fun unchangedDirectory_returnsSameSignature() {
        val novelDir = File(tempRoot, "Alpha").apply { mkdirs() }
        File(novelDir, "Chapter 1.txt").writeText("Hello chapter one")
        File(novelDir, "Chapter 2.txt").writeText("Hello chapter two")

        val sig1 = DirectoryFingerprint.computeLocal(novelDir)
        val sig2 = DirectoryFingerprint.computeLocal(novelDir)

        assertTrue("Signature should be non-blank", sig1.isNotBlank())
        assertEquals(sig1, sig2)

        // Dot-files (e.g. .progress.json) should not alter directory fingerprint
        File(novelDir, ".progress.json").writeText("""{"novelTitle":"Alpha"}""")
        val sigAfterDotFile = DirectoryFingerprint.computeLocal(novelDir)
        assertEquals(sig1, sigAfterDotFile)
    }

    @Test
    fun addedChapterFile_changesSignature() {
        val novelDir = File(tempRoot, "Beta").apply { mkdirs() }
        File(novelDir, "Chapter 1.txt").writeText("First")

        val sigBefore = DirectoryFingerprint.computeLocal(novelDir)
        File(novelDir, "Chapter 2.txt").writeText("Second")
        val sigAfter = DirectoryFingerprint.computeLocal(novelDir)

        assertTrue(sigBefore.isNotBlank())
        assertTrue(sigAfter.isNotBlank())
        assertNotEquals(sigBefore, sigAfter)
    }

    @Test
    fun scanDownloadedWebNovels_skipsUnchangedNovel() = runBlocking {
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        assertNotNull("External downloads dir must exist in Robolectric", downloadsDir)
        val novelReaderRoot = File(downloadsDir, "NovelReader").apply { mkdirs() }
        val novelDir = File(novelReaderRoot, "DeltaNovel").apply { mkdirs() }
        File(novelDir, "Chapter 1.txt").writeText("Content 1")
        File(novelDir, "Chapter 2.txt").writeText("Content 2")

        // First scan discovers novel and stores its directory signature
        val firstScan = repository.scanDownloadedWebNovels(forceFullRescan = false)
        val firstNovel = firstScan.firstOrNull { it.title == "DeltaNovel" }
        assertNotNull("DeltaNovel should be discovered on first scan", firstNovel)
        assertEquals(2, firstNovel!!.chapterCount)
        assertTrue("dirSignature must be persisted", firstNovel.dirSignature.isNotBlank())

        // Keep reference to cached chapters list to prove second scan skips rewrite
        val chaptersAfterFirst = repository.getChapters(firstNovel.id)
        assertEquals(2, chaptersAfterFirst.size)

        val secondScan = repository.scanDownloadedWebNovels(forceFullRescan = false)
        val secondNovel = secondScan.firstOrNull { it.id == firstNovel.id }
        assertNotNull(secondNovel)
        assertEquals(firstNovel.dirSignature, secondNovel!!.dirSignature)
        val chaptersAfterSecond = repository.getChapters(firstNovel.id)
        assertSame(
            "Unchanged novel chapters cache entry must not be rewritten/replaced",
            chaptersAfterFirst,
            chaptersAfterSecond
        )

        // Adding a new chapter file changes the signature and triggers targeted delta update
        File(novelDir, "Chapter 3.txt").writeText("Content 3")
        val thirdScan = repository.scanDownloadedWebNovels(forceFullRescan = false)
        val thirdNovel = thirdScan.firstOrNull { it.id == firstNovel.id }
        assertNotNull(thirdNovel)
        assertEquals(3, thirdNovel!!.chapterCount)
        assertNotEquals(firstNovel.dirSignature, thirdNovel.dirSignature)
        assertEquals(3, repository.getChapters(firstNovel.id).size)
    }
}
