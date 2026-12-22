package com.novelarrow.reader.util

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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PersistentErrorLogStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var filesDir: File

    @Before
    fun setUp() {
        filesDir = tempFolder.newFolder("files")
        PersistentErrorLogStore.init(filesDir)
    }

    @Test
    fun loadAndPrune_retains47hEntryAndDrops49hEntry() {
        val now = 1_700_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val old49h = PersistedErrorEntry(
            timestampMillis = now - (49L * hourMs),
            tag = "OldTag",
            message = "Should be dropped"
        )
        val kept47h = PersistedErrorEntry(
            timestampMillis = now - (47L * hourMs),
            tag = "MidTag",
            message = "Should be kept"
        )
        val recent10s = PersistedErrorEntry(
            timestampMillis = now - 10_000L,
            tag = "RecentTag",
            message = "Most recent",
            isCrash = true
        )

        PersistentErrorLogStore.appendSync(old49h)
        PersistentErrorLogStore.appendSync(kept47h)
        PersistentErrorLogStore.appendSync(recent10s)

        val result = PersistentErrorLogStore.loadAndPrune(nowMillis = now)

        assertEquals(2, result.size)
        assertEquals("RecentTag", result[0].tag)
        assertTrue(result[0].isCrash)
        assertEquals("MidTag", result[1].tag)
    }

    @Test
    fun loadAndPrune_skipsMalformedJsonLinesSafely() {
        val now = 1_700_000_000_000L
        val valid1 = PersistedErrorEntry(now - 5_000L, "TagOne", "Valid one")
        val valid2 = PersistedErrorEntry(now - 2_000L, "TagTwo", "Valid two")

        PersistentErrorLogStore.appendSync(valid1)
        File(filesDir, "error_crash_logs_48h.jsonl").appendText("{not valid json!!!\n")
        PersistentErrorLogStore.appendSync(valid2)

        val result = PersistentErrorLogStore.loadAndPrune(nowMillis = now)

        assertEquals(2, result.size)
        assertEquals("TagTwo", result[0].tag)
        assertEquals("TagOne", result[1].tag)
    }

    @Test
    fun appLoggerPurgeAndCap_retainsOldErrorsWhileDroppingOldDebug() {
        val now = 1_700_000_000_000L
        val threeHoursAgo = now - (3L * 60L * 60L * 1000L)

        val oldError = LogItem(
            id = 1L,
            timestampMillis = threeHoursAgo,
            timeFormatted = "01-01 00:00:00.000",
            level = LogLevel.ERROR,
            tag = "ErrorTag",
            message = "3h old error"
        )
        val oldDebug = LogItem(
            id = 2L,
            timestampMillis = threeHoursAgo,
            timeFormatted = "01-01 00:00:00.000",
            level = LogLevel.DEBUG,
            tag = "DebugTag",
            message = "3h old debug"
        )

        val result = AppLogger.purgeAndCap(listOf(oldError, oldDebug), now)

        assertEquals(1, result.size)
        assertEquals(LogLevel.ERROR, result[0].level)
        assertEquals("ErrorTag", result[0].tag)
    }

    @Test
    fun clear_removesPersistedFileEntries() {
        val now = 1_700_000_000_000L
        PersistentErrorLogStore.appendSync(
            PersistedErrorEntry(now - 1_000L, "ClearTag", "To be cleared")
        )

        PersistentErrorLogStore.clear()
        val result = PersistentErrorLogStore.loadAndPrune(nowMillis = now)

        assertTrue(result.isEmpty())
    }
}
