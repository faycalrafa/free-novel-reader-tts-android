package com.novelarrow.phonon.engine

import android.content.Context
import android.system.Os
import android.util.Log
import com.novelarrow.phonon.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

sealed interface EngineState {
    data object Preparing : EngineState
    data object Ready : EngineState
    data class Failed(val message: String) : EngineState
}

/**
 * The loaded models. The library takes one call at a time, so every native call holds [lock].
 * Nothing that stops speech may take it: [speak] holds it until the sentence is done.
 */
object PhononEngine {
    private const val TAG = "PhononEngine"

    private val lock = ReentrantLock()
    private var builtIn: PhononTTS? = null // guarded by lock
    private var packModel: Pair<File, PhononTTS>? = null // guarded by lock

    private val mutableState = MutableStateFlow<EngineState>(EngineState.Preparing)
    val state: StateFlow<EngineState> = mutableState.asStateFlow()
    private var attempt: CountDownLatch? = null // guarded by this

    /** Starts loading the built-in model, again if the last attempt failed. */
    fun prepare(context: Context) {
        start(context)
    }

    @Synchronized
    private fun start(context: Context): CountDownLatch {
        attempt?.let { if (mutableState.value !is EngineState.Failed) return it }
        val app = context.applicationContext
        val done = CountDownLatch(1)
        attempt = done
        mutableState.value = EngineState.Preparing
        thread(name = "phonon-load") {
            try {
                // The library's thread pool reads this once; one thread per core is too many on
                // phones that mix fast and slow cores.
                Os.setenv("RAYON_NUM_THREADS", "2", false)
                val folder = ModelFiles.prepare(app)
                lock.withLock { builtIn = PhononTTS(folder.path, "en") }
                mutableState.value = EngineState.Ready
            } catch (t: Throwable) {
                // Also a missing native library or too little memory, which are Errors.
                Log.w(TAG, "Cannot load the voice model", t)
                val message = (t as? UserError)?.messageRes ?: R.string.voices_load_failed
                mutableState.value = EngineState.Failed(AppLanguage.context(app).getString(message))
            } finally {
                done.countDown()
            }
        }
        return done
    }

    /**
     * Speaks [text], blocking until all audio went to [onAudio] (24 kHz mono), [onAudio]
     * returned false, or [isStopped] said so.
     */
    fun speak(
        context: Context,
        voice: PhononVoice,
        text: String,
        isStopped: () -> Boolean,
        onAudio: (FloatArray) -> Boolean,
    ) {
        val loading = start(context)
        while (!loading.await(50, TimeUnit.MILLISECONDS)) {
            if (isStopped()) return
        }
        (state.value as? EngineState.Failed)?.let { throw IOException(it.message) }
        // Waiting for another speaker must not outlast a stop.
        while (!lock.tryLock(50, TimeUnit.MILLISECONDS)) {
            if (isStopped()) return
        }
        try {
            if (isStopped()) return
            val tts = model(context, voice)
            tts.setLanguage(VoiceCatalog.engineLanguage(voice))
            tts.setVoice(voice.name)
            tts.speak(text) { samples -> !isStopped() && onAudio(samples) }
        } finally {
            lock.unlock()
        }
    }

    /** Frees the model loaded from [folder], if any. Waits for speech to end. */
    fun release(folder: File) {
        lock.withLock {
            if (packModel?.first == folder) closePack()
        }
    }

    private fun model(context: Context, voice: PhononVoice): PhononTTS {
        val code = voice.packCode ?: return builtIn ?: throw IOException("The voices are not loaded")
        val pack = LanguagePacks.ALL.firstOrNull { it.code == code }
            ?: throw IOException("Unknown language pack $code")
        val folder = LanguagePacks.folder(context, pack)
        if (!folder.isDirectory) {
            if (packModel?.first == folder) closePack()
            throw IOException("This language is not installed")
        }
        packModel?.let { if (it.first == folder) return it.second }
        closePack()
        return try {
            PhononTTS(folder.path, VoiceCatalog.engineLanguage(voice)).also { packModel = folder to it }
        } catch (t: Throwable) {
            Log.w(TAG, "Cannot load the language pack $code", t)
            throw IOException("This language could not be loaded", t)
        }
    }

    private fun closePack() {
        packModel?.second?.close()
        packModel = null
    }
}
