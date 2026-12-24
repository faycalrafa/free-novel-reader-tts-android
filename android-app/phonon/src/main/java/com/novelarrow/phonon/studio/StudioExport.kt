package com.novelarrow.phonon.studio

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import com.novelarrow.phonon.R
import com.novelarrow.phonon.engine.EngineState
import com.novelarrow.phonon.engine.PhononEngine
import com.novelarrow.phonon.engine.PhononVoice
import com.novelarrow.phonon.engine.SpeedAndPitch
import com.novelarrow.phonon.engine.VoiceCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

enum class AudioFormat(val extension: String, val mimeType: String) {
    WAV("wav", "audio/wav"),
    MP3("mp3", "audio/mpeg"),
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val progress: Float) : ExportState
    data class Done(val file: File, val name: String, val seconds: Int) : ExportState
    data class Failed(@StringRes val messageRes: Int) : ExportState
}

/** What an audio file is made from. */
data class ExportRequest(val text: String, val voice: String, val speed: Float, val format: AudioFormat)

/** Speaks one piece as 24 kHz mono floats, like [PhononEngine.speak]. */
internal fun interface Speaker {
    fun speak(text: String, isStopped: () -> Boolean, onAudio: (FloatArray) -> Boolean)
}

/** Makes audio files of texts. It outlives the screen, so turning the phone does not stop it. */
object StudioExport {
    private const val TAG = "StudioExport"
    private const val MIN_FREE_BYTES = 10_000_000L
    private const val SPEAKING_SHARE = 0.9f // of the progress of an MP3; encoding is the rest

    // One export at a time: a cancelled one is gone before the next empties the folder.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val mutableState = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = mutableState.asStateFlow()

    private var request: ExportRequest? = null // guarded by this
    private var stopped = AtomicBoolean() // guarded by this

    fun folder(context: Context): File = File(context.cacheDir, "studio")

    /** Whether the finished file was made from [wanted] and is still there. */
    @Synchronized
    fun isCurrent(wanted: ExportRequest): Boolean =
        request == wanted && (mutableState.value as? ExportState.Done)?.file?.isFile == true

    fun start(context: Context, text: String, voice: PhononVoice, speed: Float, format: AudioFormat) {
        val app = context.applicationContext
        start(folder(app), ExportRequest(text, voice.name, speed, format)) { piece, isStopped, onAudio ->
            PhononEngine.speak(app, VoiceCatalog.forText(app, voice, piece), piece, isStopped, onAudio)
        }
    }

    @Synchronized
    internal fun start(folder: File, wanted: ExportRequest, speaker: Speaker): Job {
        stopped.set(true)
        val stop = AtomicBoolean()
        stopped = stop
        request = wanted
        mutableState.value = ExportState.Working(0f)
        return scope.launch {
            try {
                val done = make(folder, wanted, speaker, stop::get) { publish(stop, ExportState.Working(it)) }
                if (done != null) publish(stop, done)
            } catch (t: Throwable) {
                // Also too little memory or a missing native library, which are Errors.
                Log.w(TAG, "Cannot make the audio file", t)
                folder.deleteRecursively()
                val message = when {
                    PhononEngine.state.value is EngineState.Failed -> R.string.voices_load_failed
                    (folder.parentFile?.usableSpace ?: 0L) < MIN_FREE_BYTES -> R.string.not_enough_storage
                    else -> R.string.studio_failed
                }
                publish(stop, ExportState.Failed(message))
            }
        }
    }

    @Synchronized
    fun cancel() {
        stopped.set(true)
        request = null
        mutableState.value = ExportState.Idle
    }

    // A cancelled export must not report anything.
    @Synchronized
    private fun publish(stop: AtomicBoolean, value: ExportState) {
        if (!stop.get()) mutableState.value = value
    }

    /** The finished file, or null when stopped, which leaves no parts behind. */
    private fun make(
        folder: File,
        wanted: ExportRequest,
        speaker: Speaker,
        isStopped: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): ExportState.Done? {
        folder.deleteRecursively()
        if (!folder.mkdirs()) throw IOException("Cannot create $folder")
        if (isStopped()) return null
        val name = audioName(wanted.text)
        val wav = File(folder, "$name.wav")
        val share = if (wanted.format == AudioFormat.MP3) SPEAKING_SHARE else 1f
        val seconds = speakInto(wav, wanted, speaker, isStopped) { onProgress(it * share) }
        var file = wav
        if (!isStopped() && wanted.format == AudioFormat.MP3) {
            file = File(folder, "$name.mp3")
            encodeMp3(wav, file)
            wav.delete()
        }
        if (isStopped()) {
            folder.deleteRecursively()
            return null
        }
        return ExportState.Done(file, name, seconds)
    }

    /** Writes the speech to [wav] and returns its length in seconds. */
    private fun speakInto(
        wav: File,
        wanted: ExportRequest,
        speaker: Speaker,
        isStopped: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): Int {
        val paragraphs = paragraphs(wanted.text).map { splitForSpeech(it) }
        val total = paragraphs.sumOf { pieces -> pieces.sumOf { it.length } }.coerceAtLeast(1)
        var spoken = 0
        val speed = SpeedAndPitch(wanted.speed, 1f)
        return WavWriter(wav).use { out ->
            paragraphs.forEachIndexed { index, pieces ->
                // 200 ms of silence, through the same processor so that it stays in order.
                if (index > 0) out.write(speed.process(FloatArray(SpeedAndPitch.SAMPLE_RATE / 5)))
                for (piece in pieces) {
                    if (isStopped()) return@use 0
                    speaker.speak(piece, isStopped) { samples ->
                        out.write(speed.process(samples))
                        !isStopped()
                    }
                    spoken += piece.length
                    onProgress(spoken.toFloat() / total)
                }
            }
            out.write(speed.finish())
            if (!isStopped() && out.dataBytes == 0L) throw IOException("The text made no sound")
            (out.dataBytes / (SpeedAndPitch.SAMPLE_RATE * 2)).toInt()
        }
    }
}
