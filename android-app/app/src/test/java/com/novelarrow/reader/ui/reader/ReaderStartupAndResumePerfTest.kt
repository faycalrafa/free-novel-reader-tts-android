package com.novelarrow.reader.ui.reader

import android.app.Application
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.ui.reader.delegate.ReaderContentLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowEnvironment

@Implements(Environment::class)
class TestShadowEnvironment : ShadowEnvironment() {
    companion object {
        @JvmStatic
        @Implementation
        fun isExternalStorageManager(): Boolean = false
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], shadows = [TestShadowEnvironment::class])
class ReaderStartupAndResumePerfTest {

    @Test
    fun onAppResumed_debouncesWithin30Seconds() {
        assertEquals(30_000L, ReaderViewModel.RESUME_DEBOUNCE_MS)

        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ReaderViewModel(app)
        val field = ReaderViewModel::class.java.getDeclaredField("lastResumeRefreshTimeMs").apply {
            isAccessible = true
        }

        vm.onAppResumed()
        val firstTimestamp = field.getLong(vm)
        assertTrue("First onAppResumed should record timestamp", firstTimestamp > 0L)

        vm.onAppResumed()
        val secondTimestamp = field.getLong(vm)
        assertEquals("Second onAppResumed within 30s must be debounced", firstTimestamp, secondTimestamp)

        // Simulate 29 seconds elapsed (still within debounce window)
        field.setLong(vm, System.currentTimeMillis() - 29_000L)
        val beforeWindowEnd = field.getLong(vm)
        vm.onAppResumed()
        assertEquals("onAppResumed at 29s must still be debounced", beforeWindowEnd, field.getLong(vm))

        // Simulate past 30 seconds elapsed (should allow refresh)
        val expiredTimestamp = System.currentTimeMillis() - (ReaderViewModel.RESUME_DEBOUNCE_MS + 500L)
        field.setLong(vm, expiredTimestamp)
        vm.onAppResumed()
        assertTrue("onAppResumed after 30s must refresh timestamp", field.getLong(vm) > expiredTimestamp)
    }

    @Test
    fun syncActiveProgress_doesNotCopyUnchangedChaptersList() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val chapters = (0 until 750).map { idx ->
                Chapter(
                    id = "ch-$idx",
                    novelId = "nov-1",
                    title = "Chapter ${idx + 1}",
                    fileUri = "/tmp/ch_$idx.txt",
                    orderIndex = idx,
                    lastReadParagraphIndex = 0,
                    isCompleted = false
                )
            }
            val novel = Novel(
                id = "nov-1",
                title = "Big Novel",
                rootTreeUri = "/tmp/novel",
                chapterCount = chapters.size,
                currentChapterIndex = 0,
                currentChapterId = "ch-0"
            )
            val stateFlow = MutableStateFlow(
                ReaderUiState(
                    novels = listOf(novel),
                    currentNovel = novel,
                    chapters = chapters,
                    currentChapter = chapters[0],
                    currentParagraphIndex = 0
                )
            )
            val loader = ReaderContentLoader(
                scope = scope,
                uiState = stateFlow,
                libraryRepository = LibraryRepository(app),
                playbackDelegateProvider = { throw AssertionError("Should not invoke playbackDelegateProvider") }
            )

            val originalChaptersRef = stateFlow.value.chapters
            val originalNovelsRef = stateFlow.value.novels

            loader.syncActiveProgress(
                novelId = "nov-1",
                chapterIndex = 0,
                chapterId = "ch-0",
                paragraphIndex = 5,
                isCompleted = false
            )

            assertSame(
                "Paragraph tick must preserve exact chapters list instance (O(1))",
                originalChaptersRef,
                stateFlow.value.chapters
            )
            assertSame(
                "Paragraph tick on same chapter must preserve exact novels list instance",
                originalNovelsRef,
                stateFlow.value.novels
            )
            assertEquals(5, stateFlow.value.currentParagraphIndex)
            assertEquals(5, stateFlow.value.currentChapter?.lastReadParagraphIndex)

            // When completion transitions false -> true, the chapters list must update that slot
            loader.syncActiveProgress(
                novelId = "nov-1",
                chapterIndex = 0,
                chapterId = "ch-0",
                paragraphIndex = 12,
                isCompleted = true
            )

            assertNotSame(
                "Completion flip must update chapters list",
                originalChaptersRef,
                stateFlow.value.chapters
            )
            assertTrue(stateFlow.value.chapters[0].isCompleted)
            assertEquals(12, stateFlow.value.chapters[0].lastReadParagraphIndex)
        } finally {
            scope.cancel()
        }
    }
}
