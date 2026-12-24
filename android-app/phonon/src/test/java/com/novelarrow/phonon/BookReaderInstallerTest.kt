package com.novelarrow.phonon

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.phonon.engine.BookReaderInstaller
import com.novelarrow.phonon.studio.StudioExport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BookReaderInstallerTest {
    @get:Rule val folder = TemporaryFolder()

    private fun asset(name: String, extra: String = "", url: String = "https://example.test/$name") =
        """{"name":"$name","size":3,"browser_download_url":"$url"$extra}"""

    private fun release(vararg assets: String) = """{"assets":[${assets.joinToString(",")}]}"""

    @Test
    fun picksTheReaderApkAndItsDigest() {
        val parsed = BookReaderInstaller.parseRelease(
            release(asset("phonon.apk"), asset("app-release.apk", ""","digest":"sha256:abc"""")),
        )!!
        assertEquals(BookReaderInstaller.Release(3, "https://example.test/app-release.apk", "abc"), parsed)
    }

    /** The provider refuses a path that names the file itself, and the installer never opens. */
    @Test
    fun theDownloadCanBeShared() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val files = listOf(BookReaderInstaller.downloadFile(app), File(StudioExport.folder(app), "a.mp3"))
        files.forEach { file ->
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            assertEquals(file.name, uri.lastPathSegment)
        }
    }

    @Test
    fun digestIsOptional() {
        assertNull(BookReaderInstaller.parseRelease(release(asset("app-release.apk")))!!.sha256)
    }

    @Test
    fun unusableReleasesAreRefused() {
        assertNull(BookReaderInstaller.parseRelease("not json"))
        assertNull(BookReaderInstaller.parseRelease(release(asset("phonon.apk"))))
        assertNull(BookReaderInstaller.parseRelease(release(asset("app-release.apk", url = "http://example.test/a"))))
    }

    @Test
    fun sizeAndDigestMustMatch() {
        val file = folder.newFile().apply { writeText("abc") }
        val sha = MessageDigest.getInstance("SHA-256").digest("abc".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val good = BookReaderInstaller.Release(3, "https://example.test/a", sha)
        assertTrue(BookReaderInstaller.isIntact(file, good))
        assertTrue(BookReaderInstaller.isIntact(file, good.copy(sha256 = null)))
        assertFalse(BookReaderInstaller.isIntact(file, good.copy(size = 4)))
        assertFalse(BookReaderInstaller.isIntact(file, good.copy(sha256 = "0".repeat(64))))
    }

    @Test
    fun onlyBookReaderWithThisAppsKeyIsTrusted() {
        val own = setOf("key")
        assertTrue(BookReaderInstaller.isTrusted(BookReaderInstaller.PACKAGE, own, own))
        assertFalse(BookReaderInstaller.isTrusted("com.other", own, own))
        assertFalse(BookReaderInstaller.isTrusted(BookReaderInstaller.PACKAGE, setOf("other"), own))
        assertFalse(BookReaderInstaller.isTrusted(BookReaderInstaller.PACKAGE, emptySet(), emptySet()))
    }
}
