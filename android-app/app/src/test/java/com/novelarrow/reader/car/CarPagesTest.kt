package com.novelarrow.reader.car

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.novelarrow.reader.car.ui.CarApp
import com.novelarrow.reader.data.model.Chapter
import com.novelarrow.reader.data.model.Novel
import com.novelarrow.reader.data.repository.LibraryRepository
import com.novelarrow.reader.data.repository.LibraryStateManager
import com.novelarrow.reader.playback.AudioPlaybackCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The car pages show the user's own library and reading place, with the player controls underneath. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1030dp-h520dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CarPagesTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val dir = File(app.cacheDir, "car_pages").apply { mkdirs() }
    private val navigator = CarNavigator()
    private lateinit var services: CarServices
    private lateinit var input: CarInput
    private lateinit var activity: ComponentActivity

    private val player get() = AudioPlaybackCoordinator
    private val progress get() = player.playbackProgressState.value

    @Before
    fun setUp() {
        LibraryRepository.clearCacheForTesting()
        player.initialize(app)
        player.libraryRepository = LibraryRepository(app)
        player.stop()
        frames(300)
        val chapters = List(CHAPTERS) { i ->
            val file = File(dir, "c$i.txt")
            if (i < 60) file.writeText((1..12).joinToString("\n\n") { "Chapter ${i + 1} paragraph $it. The road ran on between the hills, and the voice kept reading while evening came down over the fields." })
            Chapter("c$i", "n1", "Chapter ${i + 1}: The Long Road", file.absolutePath, i, isCompleted = i < 40, lastReadParagraphIndex = if (i == 41) 4 else 0)
        }
        LibraryStateManager.novelsCache = listOf(
            Novel("n1", "The Glass Citadel", chapterCount = CHAPTERS, currentChapterIndex = 41, currentChapterId = "c41", lastUpdated = 5),
            Novel("n2", "Nine Lanterns", chapterCount = 300, currentChapterIndex = 11, lastUpdated = 4)
        )
        LibraryStateManager.chaptersCache["n1"] = chapters
        LibraryStateManager.lastActiveNovelIdCache = "n1"
        LibraryStateManager.lastActiveLoaded = true
        services = CarServices(app, scope)
        input = CarInput(scope, FrameRateMeter())
        services.start()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity = controller.get()
        activity.setContent { CarApp(services, navigator, CarAreas(), input) }
        waitFor { progress.chapterIndex == 41 && progress.totalParagraphs > 0 }
        frames(600)
    }

    @After
    fun tearDown() {
        activity.finish()
        services.stop()
        player.stop()
        frames(300)
        scope.cancel()
        LibraryRepository.clearCacheForTesting()
        dir.deleteRecursively()
    }

    private fun frames(ms: Long) = repeat((ms / 16 + 1).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        if (it % 8 == 0) Thread.sleep(4)
    }

    private fun waitFor(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("timed out, player is at $progress", System.currentTimeMillis() < end)
            frames(32)
        }
    }

    private fun save(name: String) {
        frames(500)
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File("build/car-preview").apply { mkdirs() }.resolve("$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun opensAtTheLastReadPlaceAndNothingPlaysByItself() {
        assertEquals("The Glass Citadel", progress.novelTitle)
        assertEquals(41, progress.chapterIndex)
        assertEquals(4, progress.currentParagraphIndex)
        assertFalse(player.isPlaying)
        assertEquals(CarPage.Reader, navigator.current)
        assertEquals(services.paragraphs.value.size, progress.totalParagraphs)
        save("reader")
    }

    @Test
    fun everyPageDraws() {
        navigator.open(CarPage.Menu); save("menu")
        navigator.open(CarPage.Library); save("library")
        navigator.open(CarPage.Chapters("n1", "The Glass Citadel")); save("chapters")
        navigator.showReader()
        frames(500)
        input.target!!.scrollBy(0f, 300f); save("reader_browsing")
    }

    @Test
    fun controlsAndTapsDriveThePlayer() {
        services.readFrom(7)
        frames(200)
        assertEquals(7, progress.currentParagraphIndex)
        assertTrue(player.isPlaying)
        services.nextChapter()
        waitFor { progress.chapterIndex == 42 }
        services.seekToFraction(0.5f)
        assertEquals(progress.totalParagraphs / 2, progress.currentParagraphIndex)
        services.togglePlayPause()
        assertFalse(player.isPlaying)
        services.playNovel("n1", "c3")
        waitFor { progress.chapterIndex == 3 }
    }

    private companion object {
        const val CHAPTERS = 1763
    }
}
