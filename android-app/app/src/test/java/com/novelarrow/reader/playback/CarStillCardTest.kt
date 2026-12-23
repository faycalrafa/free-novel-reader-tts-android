package com.novelarrow.reader.playback

import android.content.Intent
import android.os.Looper
import android.service.media.MediaBrowserService
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** The media card in a car: one still picture for each paragraph, motion again when the car leaves. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CarStillCardTest {

    private val progress = AudioPlaybackCoordinator.javaClass.getDeclaredField("_playbackProgressState")
        .apply { isAccessible = true }
        .get(AudioPlaybackCoordinator)
        .let {
            @Suppress("UNCHECKED_CAST")
            it as MutableStateFlow<PlaybackProgress>
        }

    /** Every picture handed to the media session, repeats of the same one left out. */
    private val pictures = mutableListOf<ByteArray>()

    private val card = ServicePlaybackStateCoordinator(
        service = Robolectric.buildService(NovelAudioPlaybackService::class.java).get(),
        playerProvider = { null },
        mediaSessionProvider = { null },
        acquireWakeLock = {},
        releaseWakeLock = {},
        onMetadataUpdated = { metadata ->
            val picture = metadata.artworkData!!
            if (pictures.lastOrNull()?.contentEquals(picture) != true) pictures += picture
        }
    )

    @Before
    fun setUp() = CarConnectionMonitor.stopWatching()

    @After
    fun tearDown() {
        card.release()
        CarConnectionMonitor.stopWatching()
        CarConnectionMonitor.carSessionEnded()
        progress.value = PlaybackProgress()
    }

    private fun speak(paragraph: Int) {
        progress.value = PlaybackProgress(
            isPlaying = true,
            source = PlaybackSource.READER,
            currentParagraphText = "Paragraph number $paragraph is being read aloud."
        )
        card.updatePlaybackState(
            isPlaying = true,
            novelTitle = "Novel",
            chapterTitle = "Chapter",
            paragraphProgress = "",
            currentParagraph = paragraph,
            totalParagraphs = 20
        )
    }

    /** Runs main and background work for [millis] of real time. */
    private fun runFor(millis: Long) {
        val end = System.nanoTime() + millis * 1_000_000
        while (System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            Thread.sleep(5)
        }
    }

    private fun waitForPictures(count: Int): Boolean {
        val end = System.nanoTime() + 10_000_000_000L
        while (pictures.size < count && System.nanoTime() < end) runFor(20)
        return pictures.size >= count
    }

    @Test
    fun connecting_stopsFramesAndLeavesOneStillPicture() {
        speak(1)
        assertTrue("the card never moved", waitForPictures(4))

        CarConnectionMonitor.carSessionStarted()
        shadowOf(Looper.getMainLooper()).idle()
        val atConnect = pictures.size
        runFor(1_500)

        assertEquals(atConnect, pictures.size)
    }

    @Test
    fun newParagraphInCar_givesExactlyOneNewPicture() {
        CarConnectionMonitor.carSessionStarted()
        speak(1)
        runFor(1_500)
        val first = pictures.size

        speak(2)
        runFor(1_500)
        assertEquals(first + 1, pictures.size)

        speak(2)
        runFor(500)
        assertEquals("the same paragraph was drawn again", first + 1, pictures.size)
    }

    @Test
    fun disconnecting_resumesMotion() {
        CarConnectionMonitor.carSessionStarted()
        speak(1)
        runFor(1_000)
        val still = pictures.size

        CarConnectionMonitor.carSessionEnded()

        assertTrue("motion did not resume", waitForPictures(still + 3))
    }

    @Test
    fun otherPhoneApps_doNotStopTheCard() {
        val browse = Intent(MediaBrowserService.SERVICE_INTERFACE)
        CarConnectionMonitor.onServiceBound(browse)
        CarConnectionMonitor.onControllers(
            listOf("com.android.systemui", "com.android.bluetooth", "com.example.player", "com.novelarrow.reader")
                .flatMap { listOf(ConnectedController(it, isLegacy = true), ConnectedController(it, isLegacy = false)) }
        )
        assertFalse(CarConnectionMonitor.isConnected.value)

        speak(1)
        assertTrue("another phone app stopped the card", waitForPictures(4))
    }

    @Test
    fun carHostController_countsUntilItLeaves() {
        for (host in listOf(
            "com.google.android.projection.gearhead", "com.starfirger.BaiDroidAuto", "com.starForger.AutoDroid"
        )) {
            CarConnectionMonitor.onControllers(listOf(ConnectedController(host, isLegacy = false)))
            assertTrue(host, CarConnectionMonitor.isConnected.value)
            CarConnectionMonitor.onControllers(emptyList())
            assertFalse(host, CarConnectionMonitor.isConnected.value)
        }
    }

    @Test
    fun legacyCarBrowser_countsOnlyWhileTheServiceIsBound() {
        val browse = Intent(MediaBrowserService.SERVICE_INTERFACE)
        // Media3 keeps this entry after the car has gone.
        val listed = listOf(ConnectedController("com.starForger.AutoDroid", isLegacy = true))

        CarConnectionMonitor.onServiceBound(browse)
        CarConnectionMonitor.onControllers(listed)
        assertTrue(CarConnectionMonitor.isConnected.value)

        CarConnectionMonitor.onServiceUnbound(browse)
        CarConnectionMonitor.onControllers(listed)
        assertFalse(CarConnectionMonitor.isConnected.value)
    }

    @Test
    fun watching_startsAndStopsWithoutACar() {
        CarConnectionMonitor.startWatching(ApplicationProvider.getApplicationContext()) { null }
        runFor(100)
        assertFalse(CarConnectionMonitor.isConnected.value)
        CarConnectionMonitor.stopWatching()
    }
}
