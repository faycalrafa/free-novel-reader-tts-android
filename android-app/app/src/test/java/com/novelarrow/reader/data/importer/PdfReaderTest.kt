package com.novelarrow.reader.data.importer

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfReaderTest {
    @get:Rule val temp = TemporaryFolder()

    private val context get() = RuntimeEnvironment.getApplication()

    private fun fixture(name: String): File =
        file(temp.root, name, checkNotNull(javaClass.getResourceAsStream("/books/$name")).use { it.readBytes() })

    private fun assertNoScratchFiles() =
        assertTrue(context.cacheDir.listFiles().orEmpty().none { it.name.startsWith("pdf-") })

    @Test fun englishOutlineGivesTheChapters() {
        val progress = mutableListOf<Float>()
        val (book, pages) = PdfReader.read(context, fixture("english-outline.pdf"), progress::add)
        assertEquals("The Old Mill", book.title)
        assertEquals("en", book.language)
        assertEquals(
            listOf(
                "", "Chapter 1: The Mill", "Chapter 2: The Bridge", "Chapter 3: The Lantern",
                "Chapter 4: The Harbour", "Chapter 5: The Letter", "Chapter 6: The Return",
            ),
            book.chapters.map { it.title },
        )
        assertEquals(PageRange("", 1, 1), pages.first())
        for (number in 1..6) {
            val paragraphs = book.chapters[number].paragraphs
            assertEquals(10, paragraphs.size)
            assertEquals(
                "Chapter $number begins beside the water, where the well-known miller counted ${number + 2} sacks " +
                    "of grain and waited for the evening boat to come home.",
                paragraphs.first(),
            )
            assertTrue(paragraphs.all { it.endsWith(".") })
        }
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())
        assertNoScratchFiles()
    }

    @Test fun arabicComesOutInReadingOrderWithItsMarks() {
        val (book, _) = PdfReader.read(context, fixture("arabic-outline.pdf"))
        assertEquals("الطاحونة القديمة", book.title)
        assertEquals("ar", book.language)
        assertEquals(
            listOf("الفصل الأول: القرية", "الفصل الثاني: الجسر", "الفصل الثالث: المصباح"),
            book.chapters.map { it.title },
        )
        for (chapter in book.chapters) {
            assertEquals(8, chapter.paragraphs.size)
            assertEquals(
                "وصل سالم (وهو في العشرين) إلى المدينة سنة 1998 ومعه كتاب اسمه BookReader لا يفارقه أبدا.",
                chapter.paragraphs[0],
            )
            assertEquals("كَتَبَ الوَلَدُ الدَّرْسَ.", chapter.paragraphs[1])
            assertFalse(chapter.paragraphs.any { text -> text.any { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' } })
        }
    }

    @Test fun withoutOutlineTenPagesMakeAChapter() {
        val (book, pages) = PdfReader.read(context, fixture("arabic-pages.pdf"))
        assertEquals(listOf(PageRange("", 1, 10), PageRange("", 11, 20), PageRange("", 21, 25)), pages)
        assertEquals(listOf(30, 30, 15), book.chapters.map { it.paragraphs.size })
        assertEquals("كان السبت في الربيع يوم جديد من أيام السفر البعيد.", book.chapters[0].paragraphs[0])
        assertEquals("كان السبت في الخريف يوم جديد من أيام السفر البعيد.", book.chapters[1].paragraphs[0])
    }

    @Test fun arabicColumnsAreReadFromTheRight() {
        val paragraphs = PdfReader.read(context, fixture("arabic-columns.pdf")).book.chapters.single().paragraphs
        assertEquals(12, paragraphs.size)
        assertEquals("صحيفة القرية", paragraphs.first())
        assertEquals(
            listOf("أول", "ثاني", "ثالث", "رابع", "خامس", "سادس", "سابع", "ثامن", "تاسع", "عاشر"),
            paragraphs.subList(1, 11).map { it.substringBefore(' ') },
        )
        assertEquals("انتهت أخبار هذا اليوم.", paragraphs.last())
    }

    @Test fun scannedAndDamagedFilesAreRejected() {
        assertRejected(BookException.Reason.NO_TEXT) { PdfReader.read(context, fixture("image-only.pdf")).book }
        assertBroken { PdfReader.read(context, truncated(fixture("arabic-outline.pdf"))).book }
        assertBroken { PdfReader.read(context, file(temp.root, "x.pdf", "%PDF-1.7 nothing".toByteArray())).book }
        assertNoScratchFiles()
    }

    @Test fun onlyAPasswordForOpeningLocksTheBook() {
        fun encrypted(user: String): File {
            PDFBoxResourceLoader.init(context)
            val target = File(temp.root, "locked$user.pdf")
            PDDocument.load(fixture("arabic-outline.pdf")).use {
                it.protect(StandardProtectionPolicy("owner", user, AccessPermission()).apply { encryptionKeyLength = 128 })
                it.save(target)
            }
            return target
        }
        assertEquals(3, PdfReader.read(context, encrypted("")).book.chapters.size)
        assertRejected(BookException.Reason.LOCKED) { PdfReader.read(context, encrypted("secret")).book }
    }

    @Test fun cancellationPassesThroughAndCleansUp() {
        var cancelled = false
        try {
            PdfReader.read(context, fixture("arabic-pages.pdf"), ensureActive = { throw CancellationException() })
        } catch (e: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertNoScratchFiles()
    }
}
