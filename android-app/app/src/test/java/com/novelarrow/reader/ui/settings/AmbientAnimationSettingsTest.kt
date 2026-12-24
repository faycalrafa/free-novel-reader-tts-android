package com.novelarrow.reader.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import com.novelarrow.reader.AppScreen
import com.novelarrow.reader.SUB_SCREENS
import com.novelarrow.reader.ambient.AmbientScenes
import com.novelarrow.reader.data.backup.BackupRestoreManager
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.data.model.Paragraph
import com.novelarrow.reader.data.model.ThemeMode
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.theme.BookReaderTheme
import com.novelarrow.reader.ui.ambient.AmbientBackground
import com.novelarrow.reader.ui.ambient.AmbientClock
import com.novelarrow.reader.ui.ambient.isAmbientMotionAllowed
import com.novelarrow.reader.ui.ambient.readerAmbientStyle
import com.novelarrow.reader.ui.reader.ReaderContentView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AmbientAnimationSettingsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsFile get() = File(context.filesDir, "novel_settings_v1.json")
    private val animated = MediaCardAnimationTheme.entries - MediaCardAnimationTheme.NONE
    private var controller: ActivityController<ComponentActivity>? = null

    @Before
    fun setUp() {
        clearState()
        // Frames come only when the test moves the clock, so an endless frame loop cannot block it.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    @After
    fun tearDown() {
        closeScreen()
        clearState()
    }

    private fun clearState() {
        SettingsRepository.resetForTesting()
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        BackupRestoreManager.getNovelReaderRoots(context).forEach { it.deleteRecursively() }
    }

    @Test
    fun settingsWithoutTheFieldLoadItAsOn() {
        settingsFile.writeText("""{"theme": "LIGHT", "mediaCardAnimationTheme": "EMBERS"}""")
        val settings = SettingsRepository(context).getSettings()
        assertTrue(settings.readerAmbientEnabled)
        assertEquals(MediaCardAnimationTheme.EMBERS, settings.mediaCardAnimationTheme)
    }

    @Test
    fun readerSwitchPersistsAndLeavesTheCardAlone() = runBlocking {
        settingsFile.writeText("""{"mediaCardAnimationTheme": "SNOWFALL"}""")
        for (enabled in listOf(false, true)) {
            SettingsRepository(context).setReaderAmbientEnabled(enabled)
            SettingsRepository.resetForTesting()
            val settings = SettingsRepository(context).getSettings()
            assertEquals(enabled, settings.readerAmbientEnabled)
            assertEquals(MediaCardAnimationTheme.SNOWFALL, settings.mediaCardAnimationTheme)
        }
    }

    @Test
    fun backFromTheScreenReturnsToItsSource() {
        assertTrue(AppScreen.SETTINGS_AMBIENT_ANIMATION in SUB_SCREENS)
        assertFalse(AppScreen.SETTINGS in SUB_SCREENS)
    }

    @Test
    fun everyThemeHasAPlainLabel() {
        for (theme in MediaCardAnimationTheme.entries) {
            val label = context.getString(theme.labelRes)
            assertTrue(theme.name, label.isNotBlank())
            assertTrue(label, label.all { it.code in 32..126 })
        }
    }

    /** The card draws at 0.88; the reader's lightning may have at most 45 % of that. */
    @Test
    fun readerScenesAreSofterThanTheCard() {
        for (dark in listOf(true, false)) {
            val style = readerAmbientStyle(MediaCardAnimationTheme.RAIN_THUNDER, dark)
            assertTrue(style.intensity * style.lightning <= 0.45f * 0.88f)
            animated.forEach { assertTrue(readerAmbientStyle(it, dark).intensity < 0.88f) }
        }
    }

    /** Also under the highlight, only pinpoint centres of sparks, stars and the bolt may come closer than 4.5:1. */
    @Test
    fun readerTextKeepsContrastOverEveryScene() {
        for (theme in animated) {
            val scene = AmbientScenes.of(theme)
            for (dark in listOf(true, false)) {
                val style = readerAmbientStyle(theme, dark).copy(unit = 540f / 393f)
                val text = Color.luminance(if (dark) 0xFFE4E4E7.toInt() else 0xFF18181B.toInt()) + 0.05
                val bitmap = Bitmap.createBitmap(540, 1170, Bitmap.Config.ARGB_8888)
                for (step in 0 until 8) {
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(if (dark) 0xFF111113.toInt() else 0xFFFAFAFA.toInt())
                    scene.drawBackground(canvas, 540f, 1170f, 4f + step * 2.44f, style)
                    scene.drawForeground(canvas, 540f, 1170f, 4f + step * 2.44f, style)
                    canvas.drawColor(if (dark) 0x12FFFFFF else 0x0D000000)
                    val low = pixels(bitmap).count {
                        val page = Color.luminance(it) + 0.05
                        maxOf(page, text) / minOf(page, text) < 4.5
                    }
                    assertTrue("$theme dark=$dark step=$step: $low pixels", low <= if (dark) 540 * 1170 / 1000 else 0)
                }
            }
        }
    }

    @Test
    fun framesDoNotRecomposeAndStopWhenPausedOrInBackground() {
        val active = mutableStateOf(true)
        val activity = show {
            AmbientBackground(MediaCardAnimationTheme.SNOWFALL, active.value, isDark = true, modifier = Modifier.fillMaxSize())
        }
        settle()
        val before = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
        val first = shot(activity)
        advance(1_000)
        assertFalse("the scene does not move", first.sameAs(shot(activity)))
        assertEquals("a frame recomposed", before, Recomposer.runningRecomposers.value.sumOf { it.changeCount })

        controller!!.pause()
        assertFalse("still running in the background", isMoving(activity))
        controller!!.resume()
        assertTrue("did not resume", isMoving(activity))

        activity.window.decorView.dispatchWindowFocusChanged(false)
        advance(100)
        assertFalse("still running under the notification shade", isMoving(activity))
        activity.window.decorView.dispatchWindowFocusChanged(true)
        advance(100)
        assertTrue("did not go on after the shade closed", isMoving(activity))

        active.value = false
        advance(200)
        assertTrue("no fade out", pixels(shot(activity)).toHashSet().size > 1)
        advance(1_000)
        assertEquals("something is still drawn", 1, pixels(shot(activity)).distinct().size)
    }

    @Test
    fun frameLoopEndsAfterTheFade() = runBlocking {
        val frames = BroadcastFrameClock()
        val clock = AmbientClock()
        var now = 0L
        fun step(count: Int) = repeat(count) {
            now += 16_000_000L
            frames.sendFrame(now)
        }

        val playing = launch(Dispatchers.Unconfined + frames) { clock.run(active = true, motionAllowed = true) }
        step(80)
        assertEquals(1f, clock.opacity, 0f)
        assertTrue(playing.isActive)
        playing.cancelAndJoin()

        val fading = launch(Dispatchers.Unconfined + frames) { clock.run(active = false, motionAllowed = true) }
        step(20)
        assertTrue(clock.opacity in 0.3f..0.8f)
        step(40)
        assertEquals(0f, clock.opacity, 0f)
        assertTrue(fading.isCompleted)

        val still = launch(Dispatchers.Unconfined + frames) { clock.run(active = true, motionAllowed = false) }
        assertTrue(still.isCompleted)
        assertFalse(frames.hasAwaiters)
        assertEquals(1f, clock.opacity, 0f)
    }

    @Test
    fun removedAnimationsShowOneStillFrame() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertFalse(isAmbientMotionAllowed(context))
        val activity = show {
            AmbientBackground(MediaCardAnimationTheme.STARLIGHT, active = true, isDark = true, modifier = Modifier.fillMaxSize())
        }
        settle()
        val still = shot(activity)
        assertTrue(pixels(still).distinct().size > 50)
        advance(500)
        assertTrue(still.sameAs(shot(activity)))
    }

    /** Pictures for a human eye, in `build/ambient-preview/screens/`. */
    @Test
    fun writeScreenPreviews() {
        val dir = File("build/ambient-preview/screens").apply { mkdirs() }
        val paragraphs = List(9) { Paragraph(it, rawText = SAMPLE, spokenText = SAMPLE) }
        for (mode in ThemeMode.entries) {
            val dark = mode == ThemeMode.DARK
            fun save(name: String, content: @Composable () -> Unit) {
                val activity = show(mode, content)
                settle()
                File(dir, "${name}_${mode.name.lowercase()}.png").outputStream().use {
                    shot(activity).compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                closeScreen()
            }
            for (theme in listOf(MediaCardAnimationTheme.RAIN_THUNDER, MediaCardAnimationTheme.NONE)) {
                save("picker_${theme.name.lowercase()}") {
                    AmbientAnimationScreen(theme, {}, theme != MediaCardAnimationTheme.NONE, {}, {})
                }
            }
            save("settings") {
                GlobalSettingsScreen(
                    currentTheme = mode, onOpenDrawer = {}, onNavigateToToolbarSettings = {},
                    onNavigateToHardwareButtons = {}, onOpenAudioSettings = {}, onNavigateToAbout = {}
                )
            }
            for (theme in animated) {
                save("reader_${theme.name.lowercase()}") {
                    AmbientBackground(theme, active = true, isDark = dark, modifier = Modifier.fillMaxSize())
                    ReaderContentView(paragraphs, 2, true, 16f, autoScroll = false, onParagraphClick = {})
                }
            }
        }
        assertEquals(16, dir.listFiles { f -> f.extension == "png" }?.size)
    }

    private fun show(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit): ComponentActivity {
        val next = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller = next
        next.get().setContent {
            BookReaderTheme(mode) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        advance(32) // Compose hears about focus only once its view is attached.
        next.get().window.decorView.dispatchWindowFocusChanged(true)
        return next.get()
    }

    /** Compose shares one frame dispatcher per process; a frame it still waits for would block later screens. */
    private fun closeScreen() {
        controller?.close()
        controller = null
        advance(100)
    }

    /** One display frame at a time, because a paused choreographer gives one frame per clock step. */
    private fun advance(ms: Long) = repeat((ms / 16 + 1).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
    }

    /** Scenes are built on a real background thread; then the fade in needs its time. */
    private fun settle() {
        repeat(15) {
            advance(20)
            Thread.sleep(20)
        }
        advance(1_200)
    }

    private fun isMoving(activity: ComponentActivity): Boolean {
        advance(100)
        val before = shot(activity)
        advance(300)
        return !before.sameAs(shot(activity))
    }

    private fun shot(activity: ComponentActivity): Bitmap {
        val view = activity.findViewById<android.view.View>(android.R.id.content)
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    private fun pixels(bitmap: Bitmap) =
        IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }

    private companion object {
        const val SAMPLE = "The night wind swept across the silent courtyard as lanterns flickered. Aria stepped forward " +
            "and opened the sealed letter bearing the royal crest."
    }
}
