package com.novelarrow.reader.playback

import android.app.Application
import android.speech.tts.TextToSpeech
import com.novelarrow.reader.data.model.ReaderSettings
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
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

/** A phone whose default speech engine is `engine.one`. */
@Implements(TextToSpeech::class)
class DefaultEngineShadow : ShadowTextToSpeech() {
    @Implementation
    fun getDefaultEngine(): String = "engine.one"
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DefaultEngineShadow::class])
class SpeechEngineStartTest {

    private val app: Application = RuntimeEnvironment.getApplication()

    /** Without it Android 11 and later hide every other engine, whatever the user set as default. */
    @Test
    fun manifestAsksToSeeSpeechEngines() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        val queries = manifest.substringAfter("<queries>", "").substringBefore("</queries>")
        assertTrue(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE in queries)
    }

    /** The player compares what was asked for; comparing with the resolved engine started a second one at launch. */
    @Test
    fun theDefaultEngineCountsAsAlreadyStarted() {
        val manager = TtsManager(app) {}
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        assertEquals("engine.one", manager.getActiveEnginePackage())
        assertEquals(ReaderSettings().selectedTtsEnginePackage, manager.currentEnginePackage)
    }

    /** v5.0.1 and v5.1.0 could store "use the phone's default voice"; the chosen engine counts again. */
    @Test
    fun settingsWithTheRemovedDefaultVoiceOptionStillLoad() {
        val stored = """{"selectedTtsEnginePackage":"engine.mine","followSystemVoice":true}"""
        val settings = Json { ignoreUnknownKeys = true }.decodeFromString(ReaderSettings.serializer(), stored)
        assertEquals("engine.mine", settings.selectedTtsEnginePackage)
    }
}
