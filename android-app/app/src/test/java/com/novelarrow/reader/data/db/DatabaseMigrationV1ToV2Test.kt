package com.novelarrow.reader.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.LibraryStateManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DatabaseMigrationV1ToV2Test {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LibraryRepository.clearCacheForTesting()
        context.deleteDatabase("bookreader_room.db")
        context.deleteDatabase("test_migration_v1.db")
    }

    @After
    fun tearDown() {
        LibraryRepository.clearCacheForTesting()
        context.deleteDatabase("bookreader_room.db")
        context.deleteDatabase("test_migration_v1.db")
    }

    @Test
    fun migration1To2_preservesNovelsChaptersAndSetsEmptyDirSignature() {
        val dbName = "test_migration_v1.db"
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `novels` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `rootTreeUri` TEXT NOT NULL,
                        `chapterCount` INTEGER NOT NULL,
                        `completedCount` INTEGER NOT NULL,
                        `currentChapterIndex` INTEGER NOT NULL,
                        `lastUpdated` INTEGER NOT NULL,
                        `isWebNovel` INTEGER NOT NULL,
                        `webUrl` TEXT,
                        `isArchived` INTEGER NOT NULL,
                        `subfolderPath` TEXT,
                        `folderDocId` TEXT,
                        `isLooseRootFiles` INTEGER NOT NULL,
                        `currentChapterId` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_novels_isArchived` ON `novels` (`isArchived`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_novels_lastUpdated` ON `novels` (`lastUpdated`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chapters` (
                        `id` TEXT NOT NULL,
                        `novelId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `fileUri` TEXT NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `lastReadParagraphIndex` INTEGER NOT NULL,
                        `lastScrollOffset` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `webSourceUrl` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `novels` (
                        id, title, rootTreeUri, chapterCount, completedCount, currentChapterIndex,
                        lastUpdated, isWebNovel, webUrl, isArchived, subfolderPath, folderDocId,
                        isLooseRootFiles, currentChapterId
                    ) VALUES (
                        'n1', 'Epic Tale', '/novels/epic', 2, 1, 1,
                        1700000000000, 0, NULL, 0, 'epic', NULL, 0, 'c2'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `chapters` (
                        id, novelId, title, fileUri, orderIndex, isCompleted,
                        lastReadParagraphIndex, lastScrollOffset, sizeBytes, webSourceUrl
                    ) VALUES
                        ('c1', 'n1', 'Chapter 1', '/novels/epic/1.txt', 0, 1, 0, 0, 1024, NULL),
                        ('c2', 'n1', 'Chapter 2', '/novels/epic/2.txt', 1, 0, 5, 120, 2048, NULL)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(callback)
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val db = helper.writableDatabase

        AppDatabase.MIGRATION_1_2.migrate(db)

        db.query("SELECT id, title, chapterCount, dirSignature FROM novels WHERE id = 'n1'").use { cursor ->
            assertTrue("Expected migrated novel row", cursor.moveToFirst())
            assertEquals("n1", cursor.getString(0))
            assertEquals("Epic Tale", cursor.getString(1))
            assertEquals(2, cursor.getInt(2))
            assertEquals("", cursor.getString(3))
        }

        db.query("SELECT id, title, orderIndex, lastReadParagraphIndex FROM chapters WHERE novelId = 'n1' ORDER BY orderIndex ASC").use { cursor ->
            assertEquals(2, cursor.count)
            assertTrue(cursor.moveToFirst())
            assertEquals("c1", cursor.getString(0))
            assertEquals("Chapter 1", cursor.getString(1))
            assertTrue(cursor.moveToNext())
            assertEquals("c2", cursor.getString(0))
            assertEquals(5, cursor.getInt(3))
        }

        helper.close()
    }

    @Test
    fun lazyCache_loadsOnlyRequestedNovelChapters() = runBlocking {
        val db = AppDatabase.getInstance(context)
        db.novelDao().insertNovels(
            listOf(
                NovelEntity(id = "novel-a", title = "Novel A", chapterCount = 2),
                NovelEntity(id = "novel-b", title = "Novel B", chapterCount = 1)
            )
        )
        db.chapterDao().insertChapters(
            listOf(
                ChapterEntity(id = "a1", novelId = "novel-a", title = "A Ch 1", fileUri = "/a/1.txt", orderIndex = 0),
                ChapterEntity(id = "a2", novelId = "novel-a", title = "A Ch 2", fileUri = "/a/2.txt", orderIndex = 1),
                ChapterEntity(id = "b1", novelId = "novel-b", title = "B Ch 1", fileUri = "/b/1.txt", orderIndex = 0)
            )
        )

        val repo = LibraryRepository(context)
        val firstLoadA = repo.getChapters("novel-a")
        assertEquals(2, firstLoadA.size)
        assertTrue(LibraryStateManager.chaptersCache.containsKey("novel-a"))
        assertFalse(LibraryStateManager.chaptersCache.containsKey("novel-b"))

        // Mutate underlying DB directly: a cached second read must NOT re-query Room.
        db.chapterDao().deleteChaptersForNovel("novel-a")
        val secondLoadA = repo.getChapters("novel-a")
        assertEquals(2, secondLoadA.size)
        assertEquals(listOf("a1", "a2"), secondLoadA.map { it.id })

        // Requesting novel-b loads only novel-b on demand.
        val loadB = repo.getChapters("novel-b")
        assertEquals(1, loadB.size)
        assertEquals("b1", loadB.first().id)
        assertTrue(LibraryStateManager.chaptersCache.containsKey("novel-b"))
    }
}
