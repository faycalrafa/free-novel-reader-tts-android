package com.novelarrow.reader.data.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric gives the texts of the resources.
@RunWith(RobolectricTestRunner::class)
class AppUpdateManagerTest {

    @Test
    fun testIsNewerVersion() {
        // Tag is newer than initial 1.0 version
        assertTrue(AppUpdateManager.isNewerVersion("1.0", "v1.0.20261013154205"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.0", "v1.0.20261013154205"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.0", "v1.0.1"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.1", "1.0.2"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.20261013154205", "v1.0.20261013154206"))

        // Same version is not newer
        assertFalse(AppUpdateManager.isNewerVersion("1.0.20261013154205", "v1.0.20261013154205"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.20261013154205", "v1.0.20261013154205"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.0.0"))

        // Older version or downgrade is not newer
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.2", "v1.0.1"))
        assertFalse(AppUpdateManager.isNewerVersion("2.0.0", "v1.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.20261013154206", "v1.0.20261013154205"))
    }

    @Test
    fun betaIsOfferedOnlyLaterBetasAndStableReleases() {
        val installed = "5.0.0-beta.1"
        assertFalse(AppUpdateManager.isNewerVersion(installed, "v4.9.0"))
        assertFalse(AppUpdateManager.isNewerVersion(installed, "v5.0.0-beta.1"))
        assertTrue(AppUpdateManager.isNewerVersion(installed, "v5.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion(installed, "v5.0.0-beta.2"))
        assertTrue(AppUpdateManager.isNewerVersion(installed, "v5.0.0-rc.1"))
        assertTrue(AppUpdateManager.isNewerVersion(installed, "v5.0.1"))

        // Number parts compare as numbers, and a stable release never goes back to its own beta
        assertTrue(AppUpdateManager.isNewerVersion("5.0.0-beta.9", "v5.0.0-beta.10"))
        assertFalse(AppUpdateManager.isNewerVersion("5.0.0", "v5.0.0-beta.2"))
        assertTrue(AppUpdateManager.isNewerVersion("4.9.0", "v5.0.0-beta.1"))
        assertFalse("a beta is not replaced by the older stable version", AppUpdateManager.isNewerVersion("5.1.0-beta.1", "v5.0.1"))
    }

    @Test
    fun testGitHubReleaseJsonParsing() {
        val sampleJson = """
        {
          "tag_name": "v1.0.20261013154205",
          "name": "BookReader v1.0.20261013154205",
          "body": "### BookReader Release\n- Offline TTS\n- Background Audio",
          "html_url": "https://github.com/faycalrafa/free-novel-reader-tts-android/releases/tag/v1.0.20261013154205",
          "assets": [
            {
              "name": "app-release.apk",
              "size": 15889351,
              "browser_download_url": "https://github.com/faycalrafa/free-novel-reader-tts-android/releases/download/v1.0.20261013154205/app-release.apk",
              "content_type": "application/vnd.android.package-archive"
            }
          ]
        }
        """.trimIndent()

        val release = AppUpdateManager.parseReleaseJson(sampleJson)
        assertNotNull(release)
        assertEquals("v1.0.20261013154205", release?.tagName)
        assertEquals("BookReader v1.0.20261013154205", release?.title)
        assertEquals("app-release.apk", release?.apkName)
        assertEquals(15889351L, release?.apkSize)
        assertEquals("15.2 MB", release?.formattedSize)
    }

    @Test
    fun engineApkIsNotTakenForTheAppUpdate() {
        fun releaseWith(vararg names: String): UpdateInfo? {
            val assets = names.joinToString(",") {
                """{"name":"$it","size":1,"browser_download_url":"https://example.test/$it"}"""
            }
            return AppUpdateManager.parseReleaseJson("""{"tag_name":"v5.2.0","assets":[$assets]}""")
        }

        val both = releaseWith("phonon-engine.apk", "app-release.apk")
        assertEquals("app-release.apk", both?.apkName)
        assertEquals("https://example.test/app-release.apk", both?.downloadUrl)
        assertEquals("", releaseWith("Phonon-engine.apk")?.downloadUrl)
    }

    @Test
    fun testCertToSha256() {
        val sampleBytes = "test certificate data".toByteArray(Charsets.UTF_8)
        val fingerprint = AppUpdateManager.certToSha256(sampleBytes)
        assertTrue(fingerprint.matches(Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){31}$")))
        assertEquals(
            "2E:FD:4E:4B:04:FA:96:F1:14:32:5B:59:4A:74:1A:D7:C8:A1:C2:4B:7B:FC:FE:A1:3B:D2:7C:19:6F:5D:C9:A0",
            fingerprint
        )
    }
}
