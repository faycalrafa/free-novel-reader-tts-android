package com.novelarrow.reader.data.model

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.backup.BackupRestoreManager
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.SettingsRepository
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
import java.io.File

/** The removed Sepia theme must load as Dark and must never cost the user another setting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeModeMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsFile get() = File(context.filesDir, "novel_settings_v1.json")

    private val sepiaSettings = """
        {
            "theme": "SEPIA",
            "fontSizeSp": 21.0,
            "speechRate": 1.75,
            "autoNextChapter": false,
            "contentSelector": ".chapter-body",
            "skipWords": [{"id": "s1", "text": "advert"}],
            "mediaCardAnimationTheme": "SNOWFALL"
        }
    """.trimIndent()

    @Before
    fun setUp() = clearState()

    @After
    fun tearDown() = clearState()

    private fun clearState() {
        SettingsRepository.resetForTesting()
        LibraryRepository.clearCacheForTesting()
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        BackupRestoreManager.getNovelReaderRoots(context).forEach { it.deleteRecursively() }
    }

    private fun writeBackup() {
        val root = File(context.filesDir, "novelreader").apply { mkdirs() }
        File(root, ".novelreader_preferences.json").writeText(
            """{"readerSettings": $sepiaSettings, "sharedTts": {"speechRate": 1.75, "skipWords": [{"id": "s1", "text": "advert"}]}}"""
        )
    }

    private fun assertMigrated(settings: ReaderSettings) {
        assertEquals(ThemeMode.DARK, settings.theme)
        assertEquals(21f, settings.fontSizeSp, 0f)
        assertEquals(1.75f, settings.speechRate, 0f)
        assertFalse(settings.autoNextChapter)
        assertEquals(".chapter-body", settings.contentSelector)
        assertEquals(listOf("advert"), settings.skipWords.map { it.text })
        assertEquals(MediaCardAnimationTheme.SNOWFALL, settings.mediaCardAnimationTheme)
    }

    @Test
    fun savedSepiaLoadsAsDarkAndKeepsOtherSettings() {
        settingsFile.writeText(sepiaSettings)
        assertMigrated(SettingsRepository(context).getSettings())
    }

    @Test
    fun migratedSettingsAreSavedWithTheNewName() = runBlocking {
        settingsFile.writeText(sepiaSettings)
        SettingsRepository(context).setAutoScroll(false)
        assertFalse(settingsFile.readText().contains("SEPIA"))

        SettingsRepository.resetForTesting()
        assertMigrated(SettingsRepository(context).getSettings())
    }

    @Test
    fun firstInstallRestoresSepiaBackup() {
        writeBackup()
        assertMigrated(SettingsRepository(context).getSettings())
    }

    @Test
    fun manualRestoreAcceptsSepiaBackup() = runBlocking {
        settingsFile.writeText("""{"theme": "LIGHT"}""")
        val repository = SettingsRepository(context)
        assertEquals(ThemeMode.LIGHT, repository.getSettings().theme)

        writeBackup()
        val report = BackupRestoreManager.detectExistingConfigs(context)
        BackupRestoreManager.restoreAllData(context, report, repository, LibraryRepository(context))
        assertMigrated(repository.getSettings())
    }

    @Test
    fun lightSurvivesAndNewInstallsStartDark() {
        assertEquals(ThemeMode.DARK, SettingsRepository(context).getSettings().theme)
        SettingsRepository.resetForTesting()
        settingsFile.writeText("""{"theme": "LIGHT"}""")
        assertEquals(ThemeMode.LIGHT, SettingsRepository(context).getSettings().theme)
        assertTrue(ThemeMode.entries.size == 2)
    }
}
