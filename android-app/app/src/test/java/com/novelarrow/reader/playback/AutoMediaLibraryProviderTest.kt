package com.novelarrow.reader.playback

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.db.AppDatabase
import com.novelarrow.reader.data.db.toEntity
import com.novelarrow.reader.data.export.AudioFileItem
import com.novelarrow.reader.data.export.AudioFolderItem
import com.novelarrow.reader.data.export.AudioLibraryContent
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AutoMediaLibraryProviderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var repository: LibraryRepository
    private lateinit var db: AppDatabase
    private var fakeAudioContent: AudioLibraryContent = AudioLibraryContent()
    private lateinit var provider: AutoMediaLibraryProvider

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LibraryRepository.clearCacheForTesting()
        db = AppDatabase.getInstance(context)
        repository = LibraryRepository(context)
        fakeAudioContent = AudioLibraryContent()
        provider = AutoMediaLibraryProvider(
            context = context,
            libraryRepository = repository,
            audioLibraryScanner = { fakeAudioContent }
        )
    }

    @After
    fun tearDown() {
        LibraryRepository.clearCacheForTesting()
    }

    private suspend fun insertNovelWithChapters(
        id: String,
        title: String,
        chapterCount: Int,
        currentChapterIndex: Int = 0,
        lastUpdated: Long = System.currentTimeMillis()
    ): Novel {
        val novel = Novel(
            id = id,
            title = title,
            chapterCount = chapterCount,
            currentChapterIndex = currentChapterIndex,
            lastUpdated = lastUpdated,
            currentChapterId = if (chapterCount > 0) "${id}_ch_${currentChapterIndex + 1}" else null
        )
        db.novelDao().insertNovel(novel.toEntity())
        val chapters = (0 until chapterCount).map { idx ->
            Chapter(
                id = "${id}_ch_${idx + 1}",
                novelId = id,
                title = "Chapter ${idx + 1}",
                fileUri = "file:///fake/$id/ch_${idx + 1}.txt",
                orderIndex = idx
            ).toEntity()
        }
        chapters.chunked(250).forEach { batch ->
            db.chapterDao().insertChapters(batch)
        }
        return novel
    }

    @Test
    fun rootReturnsThreeTabs() = runBlocking {
        val root = provider.getRootItem()
        assertEquals(AutoMediaIds.ROOT_ID, root.mediaId)
        assertTrue(root.mediaMetadata.isBrowsable == true)
        assertFalse(root.mediaMetadata.isPlayable == true)

        val children = provider.getChildren(AutoMediaIds.ROOT_ID)
        assertEquals(3, children.size)
        assertEquals(
            listOf(AutoMediaIds.TAB_CONTINUE, AutoMediaIds.TAB_NOVELS, AutoMediaIds.TAB_AUDIO_STUDIO),
            children.map { it.mediaId }
        )
        assertEquals(
            listOf("Continue Listening", "Novels", "Audio Studio"),
            children.map { it.mediaMetadata.title?.toString() }
        )
        assertTrue(children.all { it.mediaMetadata.isBrowsable == true && it.mediaMetadata.isPlayable == false })
    }

    @Test
    fun largeNovel750Chapters_chunksIntoRangesOf100WithPinnedContinue() = runBlocking {
        val novel = insertNovelWithChapters(
            id = "novel_large",
            title = "Epic Saga",
            chapterCount = 750,
            currentChapterIndex = 11
        )

        val children = provider.getChildren(AutoMediaIds.novelId(novel.id))
        assertEquals(9, children.size)

        val continueItem = children.first()
        assertEquals(AutoMediaIds.novelContinueId(novel.id), continueItem.mediaId)
        assertEquals("Continue: Ch. 12", continueItem.mediaMetadata.title?.toString())
        assertTrue(continueItem.mediaMetadata.isPlayable == true)
        assertFalse(continueItem.mediaMetadata.isBrowsable == true)

        val chunks = children.drop(1)
        assertEquals(8, chunks.size)
        assertEquals("Chapters 1–100", chunks.first().mediaMetadata.title?.toString())
        assertEquals(AutoMediaIds.chapterChunkId(novel.id, 0, 99), chunks.first().mediaId)
        assertEquals("Chapters 101–200", chunks[1].mediaMetadata.title?.toString())
        assertEquals("Chapters 701–750", chunks.last().mediaMetadata.title?.toString())
        assertEquals(AutoMediaIds.chapterChunkId(novel.id, 700, 749), chunks.last().mediaId)
        assertTrue(chunks.all { it.mediaMetadata.isBrowsable == true && it.mediaMetadata.isPlayable == false })

        val lastChunkItems = provider.getChildren(chunks.last().mediaId)
        assertEquals(50, lastChunkItems.size)
        assertEquals("Chapter 701", lastChunkItems.first().mediaMetadata.title?.toString())
        assertEquals("Chapter 750", lastChunkItems.last().mediaMetadata.title?.toString())
        assertEquals(AutoMediaIds.chapterId(novel.id, "novel_large_ch_701"), lastChunkItems.first().mediaId)
        assertTrue(lastChunkItems.all { it.mediaMetadata.isPlayable == true })
    }

    @Test
    fun smallNovel_listsChaptersDirectly() = runBlocking {
        val novel = insertNovelWithChapters(
            id = "novel_small",
            title = "Short Story",
            chapterCount = 12,
            currentChapterIndex = 2
        )

        val children = provider.getChildren(AutoMediaIds.novelId(novel.id))
        assertEquals(13, children.size)

        val continueItem = children.first()
        assertEquals(AutoMediaIds.novelContinueId(novel.id), continueItem.mediaId)
        assertEquals("Continue: Ch. 3", continueItem.mediaMetadata.title?.toString())

        val chapters = children.drop(1)
        assertEquals(12, chapters.size)
        assertEquals(AutoMediaIds.chapterId(novel.id, "novel_small_ch_1"), chapters.first().mediaId)
        assertEquals("Chapter 1", chapters.first().mediaMetadata.title?.toString())
        assertEquals("Chapter 12", chapters.last().mediaMetadata.title?.toString())
        assertTrue(chapters.all { it.mediaMetadata.isPlayable == true && it.mediaMetadata.isBrowsable == false })
    }

    @Test
    fun pagination_respectsPageAndPageSize() = runBlocking {
        val novel = insertNovelWithChapters(
            id = "novel_paged",
            title = "Paged Novel",
            chapterCount = 250,
            currentChapterIndex = 0
        )

        val page0 = provider.getChildren(AutoMediaIds.chapterChunkId(novel.id, 0, 99), page = 0, pageSize = 20)
        val page1 = provider.getChildren(AutoMediaIds.chapterChunkId(novel.id, 0, 99), page = 1, pageSize = 20)
        val page4 = provider.getChildren(AutoMediaIds.chapterChunkId(novel.id, 0, 99), page = 4, pageSize = 20)
        val outOfRange = provider.getChildren(AutoMediaIds.chapterChunkId(novel.id, 0, 99), page = 5, pageSize = 20)

        assertEquals(20, page0.size)
        assertEquals("Chapter 1", page0.first().mediaMetadata.title?.toString())
        assertEquals("Chapter 20", page0.last().mediaMetadata.title?.toString())
        assertEquals(20, page1.size)
        assertEquals("Chapter 21", page1.first().mediaMetadata.title?.toString())
        assertEquals("Chapter 40", page1.last().mediaMetadata.title?.toString())
        assertEquals(20, page4.size)
        assertEquals("Chapter 81", page4.first().mediaMetadata.title?.toString())
        assertEquals("Chapter 100", page4.last().mediaMetadata.title?.toString())
        assertTrue(outOfRange.isEmpty())

        val novelPage0 = provider.getChildren(AutoMediaIds.novelId(novel.id), page = 0, pageSize = 2)
        val novelPage1 = provider.getChildren(AutoMediaIds.novelId(novel.id), page = 1, pageSize = 2)
        assertEquals(AutoMediaIds.novelContinueId(novel.id), novelPage0.first().mediaId)
        assertEquals(AutoMediaIds.chapterChunkId(novel.id, 0, 99), novelPage0[1].mediaId)
        assertEquals(AutoMediaIds.chapterChunkId(novel.id, 100, 199), novelPage1[0].mediaId)
        assertEquals(AutoMediaIds.chapterChunkId(novel.id, 200, 249), novelPage1[1].mediaId)
    }

    @Test
    fun audioStudio_listsFoldersAndTracks() = runBlocking {
        val folderDir = tempFolder.newFolder("MyAudiobook")
        val track1 = File(folderDir, "01 Intro.mp3").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val track2 = File(folderDir, "02 Action.mp3").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
        val standalone = tempFolder.newFile("Bonus Episode.mp3").apply { writeBytes(byteArrayOf(9, 8, 7)) }

        fakeAudioContent = AudioLibraryContent(
            folders = listOf(
                AudioFolderItem(
                    folder = folderDir,
                    name = "MyAudiobook",
                    files = listOf(AudioFileItem(track1), AudioFileItem(track2))
                )
            ),
            standaloneFiles = listOf(AudioFileItem(standalone))
        )

        val studioChildren = provider.getChildren(AutoMediaIds.TAB_AUDIO_STUDIO)
        assertEquals(2, studioChildren.size)

        val folderItem = studioChildren[0]
        assertEquals(AutoMediaIds.audioFolderId("MyAudiobook"), folderItem.mediaId)
        assertTrue(folderItem.mediaMetadata.isBrowsable == true)
        assertFalse(folderItem.mediaMetadata.isPlayable == true)

        val standaloneItem = studioChildren[1]
        assertEquals(AutoMediaIds.audioFileId(standalone.canonicalPath), standaloneItem.mediaId)
        assertTrue(standaloneItem.mediaMetadata.isPlayable == true)
        assertEquals("Bonus Episode", standaloneItem.mediaMetadata.title?.toString())

        val folderTracks = provider.getChildren(folderItem.mediaId)
        assertEquals(2, folderTracks.size)
        assertEquals(AutoMediaIds.audioFileId(track1.canonicalPath), folderTracks[0].mediaId)
        assertEquals(AutoMediaIds.audioFileId(track2.canonicalPath), folderTracks[1].mediaId)
        assertTrue(folderTracks.all { it.mediaMetadata.isPlayable == true })

        val resolved = provider.getItem(folderTracks[0].mediaId)
        assertNotNull(resolved)
        assertEquals("01 Intro", resolved?.mediaMetadata?.title?.toString())
        val parsed = AutoMediaIds.parse(folderTracks[0].mediaId)
        assertEquals(ParsedAutoMediaId.AudioFile(track1.canonicalPath), parsed)
    }

    @Test
    fun emptyLibrary_returnsEmptyList() = runBlocking {
        assertTrue(provider.getChildren(AutoMediaIds.TAB_CONTINUE).isEmpty())
        assertTrue(provider.getChildren(AutoMediaIds.TAB_NOVELS).isEmpty())
        assertTrue(provider.getChildren(AutoMediaIds.TAB_AUDIO_STUDIO).isEmpty())
        assertTrue(provider.buildResumptionPlaylist().isEmpty())
        assertTrue(provider.search("anything").isEmpty())
    }
}
