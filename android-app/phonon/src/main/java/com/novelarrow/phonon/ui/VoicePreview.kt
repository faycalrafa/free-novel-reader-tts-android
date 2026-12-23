package com.novelarrow.phonon.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.engine.SampleTexts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Plays voice samples through this app's own speech engine. Call it from the main thread. */
class VoicePreview(context: Context) {
    private val mutablePlaying = MutableStateFlow<String?>(null)
    /** The name of the voice being played. */
    val playing: StateFlow<String?> = mutablePlaying.asStateFlow()

    private var ready = false
    private var failed = false
    private var waiting: PhononVoice? = null // asked for before the engine was bound
    private var requests = 0
    @Volatile private var current: String? = null // the id of the utterance in progress

    private val speech: TextToSpeech =
        TextToSpeech(context.applicationContext, { status -> onBound(status) }, context.packageName)

    fun toggle(voice: PhononVoice) {
        if (mutablePlaying.value == voice.name) {
            stop()
            return
        }
        if (failed) {
            Log.w(TAG, "Cannot play a sample: the speech engine did not start")
            return
        }
        mutablePlaying.value = voice.name
        if (ready) speak(voice) else waiting = voice
    }

    fun stop() {
        waiting = null
        current = null
        mutablePlaying.value = null
        if (ready && speech.stop() != TextToSpeech.SUCCESS) Log.w(TAG, "Could not stop the sample")
    }

    fun close() {
        stop()
        ready = false
        speech.shutdown()
    }

    private fun onBound(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "The speech engine did not start: $status")
            failed = true
            waiting = null
            mutablePlaying.value = null
            return
        }
        ready = true
        speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) = finished(utteranceId)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                Log.w(TAG, "The sample failed")
                finished(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "The sample failed: $errorCode")
                finished(utteranceId)
            }
        })
        waiting?.let { speak(it) }
        waiting = null
    }

    private fun speak(voice: PhononVoice) {
        val id = "sample-${++requests}"
        current = id
        val chosen = Voice(voice.name, voice.locale, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_LOW, false, emptySet())
        val result = if (speech.setVoice(chosen) == TextToSpeech.SUCCESS) {
            speech.speak(SampleTexts.forLanguage(voice.language), TextToSpeech.QUEUE_FLUSH, null, id)
        } else {
            TextToSpeech.ERROR
        }
        if (result != TextToSpeech.SUCCESS) {
            Log.w(TAG, "Cannot play a sample of ${voice.name}")
            finished(id)
        }
    }

    // A late report about an earlier sample must not reset the button of the new one.
    private fun finished(utteranceId: String?) {
        val name = mutablePlaying.value
        if (utteranceId == current) mutablePlaying.update { if (it == name) null else it }
    }

    private companion object {
        const val TAG = "VoicePreview"
    }
}
