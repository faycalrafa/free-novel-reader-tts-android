package com.novelarrow.reader.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipBookTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun limitsEntriesAndBytes() {
        val file = zip(temp.root, "a.zip", "../a" to ARABIC, "b" to ARABIC)
        ZipBook(file).use { assertEquals(ARABIC, String(it.bytes("../a")!!)) }
        fun reason(block: () -> Unit) = assertThrows(BookException::class.java) { block() }.reason
        assertEquals(BookException.Reason.TOO_LARGE, reason { ZipBook(file, maxEntries = 1) })
        assertEquals(BookException.Reason.TOO_LARGE, reason { ZipBook(file, maxEntryBytes = 10).use { it.bytes("b") } })
        val total = ARABIC.toByteArray().size + 1L
        assertEquals(
            BookException.Reason.TOO_LARGE,
            reason { ZipBook(file, maxTotalBytes = total).use { it.bytes("b"); it.bytes("b") } },
        )
    }
}
