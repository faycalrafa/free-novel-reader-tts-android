package com.novelarrow.reader.playback

import android.app.Application
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.novelarrow.reader.data.model.ReaderSettings
import com.novelarrow.reader.data.repository.SettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale

/** An engine whose default voice and package can change, as in Android's settings. */
@Implements(TextToSpeech::class)
class SystemDefaultEngine : ShadowTextToSpeech() {
    @Implementation
    fun getDefaultVoice(): Voice? = systemVoice

    @Implementation
    fun getDefaultEngine(): String = systemEngine

    companion object {
        var systemVoice: Voice? = null
        var systemEngine = "engine.one"
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [SystemDefaultEngine::class])
class SystemVoiceTest {

    private val app: Application = RuntimeEnvironment.getApplication()

    private fun voice(name: String, locale: Locale) =
        Voice(name, locale, Voice.QUALITY_HIGH, Voice.LATENCY_LOW, false, emptySet())

    private val engine get() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
    private fun start() = engine.onInitListener.onInit(TextToSpeech.SUCCESS)

    @Test
    fun followsTheSystemVoiceInsteadOfTheChosenOne() {
        SystemDefaultEngine.systemVoice = voice("system-uk", Locale.UK)
        SystemDefaultEngine.systemEngine = "engine.one"
        ShadowTextToSpeech.addVoice(voice("chosen", Locale.US))
        val manager = TtsManager(app) {}
        start()
        manager.setVoiceByName("chosen")
        assertEquals("chosen", engine.currentVoice.name)

        manager.followSystemVoice = true
        manager.setVoiceByName("chosen")
        manager.speak(0, "An English sentence for the system voice.")
        assertEquals("system-uk", engine.currentVoice.name)

        SystemDefaultEngine.systemVoice = voice("system-au", Locale("en", "AU"))
        manager.refreshSystemVoice {}
        manager.setVoiceByName("chosen")
        assertEquals("a change in Android's settings is followed", "system-au", engine.currentVoice.name)

        manager.followSystemVoice = false
        manager.setVoiceByName("chosen")
        assertEquals("the chosen voice comes back", "chosen", engine.currentVoice.name)
    }

    @Test
    fun aNewDefaultEngineIsStarted() {
        SystemDefaultEngine.systemVoice = voice("system-uk", Locale.UK)
        SystemDefaultEngine.systemEngine = "engine.one"
        val manager = TtsManager(app) {}
        start()
        val before = ShadowTextToSpeech.getLastTextToSpeechInstance()
        manager.followSystemVoice = true
        manager.refreshSystemVoice {}
        assertTrue("same engine, no restart", before === ShadowTextToSpeech.getLastTextToSpeechInstance())

        SystemDefaultEngine.systemEngine = "engine.two"
        var isReady = false
        manager.refreshSystemVoice { isReady = it }
        assertFalse(before === ShadowTextToSpeech.getLastTextToSpeechInstance())
        start()
        assertTrue(isReady && manager.isInitialized)
    }

    /** Without it Android 11 and later hide every other engine, whatever the user set as default. */
    @Test
    fun manifestAsksToSeeSpeechEngines() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        val queries = manifest.substringAfter("<queries>", "").substringBefore("</queries>")
        assertTrue(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE in queries)
    }

    @Test
    fun startingThePlayerStartsTheEngineOnce() {
        val before = ShadowTextToSpeech.getLastTextToSpeechInstance()
        AudioPlaybackCoordinator.initialize(app)
        val started = ShadowTextToSpeech.getLastTextToSpeechInstance()
        assertFalse(before === started)
        repeat(20) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertTrue("a second engine was started", started === ShadowTextToSpeech.getLastTextToSpeechInstance())
    }

    @Test
    fun onlyAnotherScriptOverridesTheSystemVoice() {
        val arabic = "كانت الليلة هادئة في ساحة القصر القديمة."
        assertTrue(SystemVoice.canRead(Locale.US, "A plain English sentence."))
        assertTrue("a guessed language must not replace the user's voice", SystemVoice.canRead(Locale("es", "ES"), "Una frase sencilla en el camino."))
        assertFalse(SystemVoice.canRead(Locale.US, arabic))
        assertTrue(SystemVoice.canRead(Locale("ar"), arabic))
        assertFalse(SystemVoice.canRead(Locale("ar"), "A plain English sentence."))
    }

    @Test
    fun choosingAVoiceEndsFollowingAndChoicesAreKept() = runBlocking {
        val settings = SettingsRepository(app)
        assertFalse(ReaderSettings().followSystemVoice)
        settings.setVoice("chosen")
        settings.setSelectedTtsEnginePackage("engine.mine")
        settings.setFollowSystemVoice(true)
        assertEquals("chosen", settings.getSettings().selectedVoiceName)
        assertNull("the system engine is used", settings.getSettings().enginePackageToUse)
        settings.setSpeechRate(1.5f)
        assertTrue("speed changes keep following", settings.getSettings().followSystemVoice)

        settings.setVoice("other")
        assertFalse(settings.getSettings().followSystemVoice)
        assertEquals("engine.mine", settings.getSettings().enginePackageToUse)
    }
}
