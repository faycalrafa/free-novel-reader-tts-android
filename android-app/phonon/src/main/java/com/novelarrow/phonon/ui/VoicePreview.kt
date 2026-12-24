package com.novelarrow.phonon.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.engine.SampleTexts
import com.novelarrow.phonon.studio.splitForSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Plays voice samples and the studio's text through this app's own speech engine. Call it from the main thread. */
class VoicePreview(context: Context) {
    private val mutablePlaying = MutableStateFlow<String?>(null)
    /** The name of the voice whose sample is being played, or [STUDIO]. */
    val playing: StateFlow<String?> = mutablePlaying.asStateFlow()

    private var ready = false
    private var failed = false
    private var waiting: (() -> Unit)? = null // asked for before the engine was bound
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
        if (ready) sample(voice) else waiting = { sample(voice) }
    }

    /** Reads [text] aloud, piece by piece. */
    fun speak(text: String, voice: PhononVoice, speed: Float) {
        stop()
        if (failed) {
            Log.w(TAG, "Cannot read the text: the speech engine did not start")
            return
        }
        mutablePlaying.value = STUDIO
        if (ready) read(text, voice, speed) else waiting = { read(text, voice, speed) }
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
        waiting?.invoke()
        waiting = null
    }

    private fun sample(voice: PhononVoice) {
        val id = "sample-${++requests}"
        current = id
        val result = if (select(voice, 1f)) {
            speech.speak(SampleTexts.forLanguage(voice.language), TextToSpeech.QUEUE_FLUSH, null, id)
        } else {
            TextToSpeech.ERROR
        }
        if (result != TextToSpeech.SUCCESS) {
            Log.w(TAG, "Cannot play a sample of ${voice.name}")
            finished(id)
        }
    }

    private fun read(text: String, voice: PhononVoice, speed: Float) {
        val pieces = splitForSpeech(text)
        val request = ++requests
        // The last piece ends the reading.
        val last = "studio-$request-${pieces.lastIndex}"
        current = last
        var queued = pieces.isNotEmpty() && select(voice, speed)
        var mode = TextToSpeech.QUEUE_FLUSH
        for ((index, piece) in pieces.withIndex()) {
            if (!queued) break
            queued = speech.speak(piece, mode, null, "studio-$request-$index") == TextToSpeech.SUCCESS
            mode = TextToSpeech.QUEUE_ADD
        }
        if (!queued) {
            Log.w(TAG, "Cannot read the text with ${voice.name}")
            stop()
        }
    }

    private fun select(voice: PhononVoice, speed: Float): Boolean {
        val chosen = Voice(voice.name, voice.locale, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_LOW, false, emptySet())
        return speech.setVoice(chosen) == TextToSpeech.SUCCESS && speech.setSpeechRate(speed) == TextToSpeech.SUCCESS
    }

    // A late report about an earlier sample must not reset the button of the new one.
    private fun finished(utteranceId: String?) {
        val name = mutablePlaying.value
        if (utteranceId == current) mutablePlaying.update { if (it == name) null else it }
    }

    companion object {
        /** What [playing] holds while the studio's text is read. */
        const val STUDIO = "studio:"
        private const val TAG = "VoicePreview"
    }
}
