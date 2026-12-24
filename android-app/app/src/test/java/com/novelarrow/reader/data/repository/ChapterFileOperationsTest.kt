package com.novelarrow.reader.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.model.Chapter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ChapterFileOperationsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun read(bytes: ByteArray): String {
        val file = folder.newFile().apply { writeBytes(bytes) }
        val chapter = Chapter(id = "1", novelId = "n", title = "1", fileUri = file.absolutePath, orderIndex = 0)
        return ChapterFileOperations.readChapterContent(ApplicationProvider.getApplicationContext<Context>(), chapter)
    }

    @Test fun readsWindows1256AndUtf8Chapters() {
        val text = "كان يا ما كان في قديم الزمان."
        assertEquals(text, read(text.toByteArray(charset("windows-1256"))))
        assertEquals(text, read(text.toByteArray(Charsets.UTF_8)))
    }
}
