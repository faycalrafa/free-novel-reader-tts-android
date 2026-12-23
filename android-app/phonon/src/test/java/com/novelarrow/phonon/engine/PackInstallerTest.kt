package com.novelarrow.phonon.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackInstallerTest {
    // Under the build folder: the installer asks for more free space than a small /tmp may have.
    @get:Rule val folder = TemporaryFolder(File("build/tmp").apply { mkdirs() })

    private val template = LanguagePack("xx", Locale.ENGLISH, "", 0, listOf("One"))
    private val members = LanguagePacks.members(template).toList()

    private fun zip(names: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for (name in names) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(name.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun packFor(bytes: ByteArray) = template.copy(
        bytes = bytes.size.toLong(),
        sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
    )

    private fun target() = File(folder.root, "packs/xx-test")

    private fun install(pack: LanguagePack, bytes: ByteArray, isCancelled: () -> Boolean = { false }) =
        PackInstaller.install(pack, target(), ByteArrayInputStream(bytes), isCancelled) {}

    private fun assertNothingLeft() {
        assertFalse(target().exists())
        assertEquals(emptyList<String>(), File(folder.root, "packs").list().orEmpty().toList())
    }

    private fun assertRefused(pack: LanguagePack, bytes: ByteArray) {
        assertThrows(IOException::class.java) { install(pack, bytes) }
        assertNothingLeft()
    }

    @Test
    fun goodPackInstalls() {
        val bytes = zip(members)
        install(packFor(bytes), bytes)
        assertArrayEquals("voices/One.safetensors".toByteArray(), File(target(), "voices/One.safetensors").readBytes())
        assertTrue(File(target(), "model.safetensors").isFile)
        assertFalse(File(target(), "default-voice.safetensors").exists())
        assertEquals(listOf("xx-test"), File(folder.root, "packs").list()!!.toList())
    }

    @Test
    fun wrongHashIsRefused() {
        val bytes = zip(members)
        assertRefused(packFor(bytes).copy(sha256 = "0".repeat(64)), bytes)
    }

    @Test
    fun unexpectedEntryIsRefused() {
        val bytes = zip(members + "extra.txt")
        assertRefused(packFor(bytes), bytes)
    }

    @Test
    fun entryOutsideTheFolderIsRefused() {
        val bytes = zip(members + "../escape.txt")
        assertRefused(packFor(bytes), bytes)
        assertFalse(File(folder.root, "escape.txt").exists())
    }

    @Test
    fun missingMemberIsRefused() {
        val bytes = zip(members.drop(1))
        assertRefused(packFor(bytes), bytes)
    }

    @Test
    fun cancelLeavesNothing() {
        val bytes = zip(members)
        var checks = 0
        // Late enough that the download is in and unpacking has started.
        assertThrows(InterruptedIOException::class.java) { install(packFor(bytes), bytes) { ++checks > 5 } }
        assertNothingLeft()
    }
}
