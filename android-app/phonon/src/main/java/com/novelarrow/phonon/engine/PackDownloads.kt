package com.novelarrow.phonon.engine

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import com.novelarrow.phonon.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

sealed interface PackState {
    data object NotInstalled : PackState
    data class Downloading(val progress: Float) : PackState
    data object Installed : PackState
    data class Failed(val message: String) : PackState
}

/** Downloads and removals, which outlive the screen that started them. */
object PackDownloads {
    private const val TAG = "PackDownloads"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val jobs = HashMap<String, Job>() // the running or last download of each pack
    // Held while a pack's files are changed, so two operations never share them.
    private val guards = LanguagePacks.ALL.associate { it.code to Any() }
    private val mutableStates = MutableStateFlow<Map<String, PackState>>(emptyMap())
    val states: StateFlow<Map<String, PackState>> = mutableStates.asStateFlow()

    @Synchronized
    fun initialize(context: Context) {
        if (jobs.values.none { it.isActive }) {
            LanguagePacks.root(context).listFiles()
                ?.filter { it.name.startsWith(".incoming-") || it.name.startsWith(".removing-") }
                ?.forEach { delete(it) }
        }
        mutableStates.value = LanguagePacks.ALL.associate { it.code to installedState(context, it) }
    }

    @Synchronized
    fun download(context: Context, pack: LanguagePack) {
        if (mutableStates.value[pack.code] is PackState.Downloading) return
        val app = context.applicationContext
        set(pack, PackState.Downloading(0f))
        jobs[pack.code] = scope.launch {
            val job = coroutineContext.job
            synchronized(guards.getValue(pack.code)) { fetch(app, pack, job) }
        }
    }

    private fun fetch(context: Context, pack: LanguagePack, job: Job) {
        if (!job.isActive) return
        val target = LanguagePacks.folder(context, pack)
        var percent = 0
        try {
            if (!target.isDirectory) {
                PackInstaller.download(pack, target, { !job.isActive }) { bytes ->
                    val now = (bytes * 100 / pack.bytes).toInt()
                    if (now != percent) {
                        percent = now
                        setIfActive(job, pack, PackState.Downloading(now / 100f))
                    }
                }
            }
            // Even if cancel came too late: the pack is there.
            set(pack, PackState.Installed)
        } catch (e: IOException) {
            // A timeout is also an InterruptedIOException, so the job says whether this was a cancel.
            Log.w(TAG, "Download of ${pack.code} stopped", e)
            val error = e as? UserError
            val message = text(context, error?.messageRes ?: R.string.pack_download_failed, error?.args.orEmpty())
            setIfActive(job, pack, PackState.Failed(message))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Download of ${pack.code} failed", e)
            setIfActive(job, pack, PackState.Failed(text(context, R.string.pack_download_failed)))
        }
    }

    private fun text(context: Context, @StringRes id: Int, args: List<Any> = emptyList()): String =
        AppLanguage.context(context).getString(id, *args.toTypedArray())

    @Synchronized
    fun cancel(pack: LanguagePack) {
        if (mutableStates.value[pack.code] !is PackState.Downloading) return
        jobs[pack.code]?.cancel()
        set(pack, PackState.NotInstalled)
    }

    @Synchronized
    fun remove(context: Context, pack: LanguagePack) {
        cancel(pack)
        val app = context.applicationContext
        scope.launch {
            synchronized(guards.getValue(pack.code)) { delete(app, pack) }
        }
    }

    private fun delete(context: Context, pack: LanguagePack) {
        val folder = LanguagePacks.folder(context, pack)
        PhononEngine.release(folder)
        val retired = File(LanguagePacks.root(context), ".removing-${pack.code}")
        delete(retired)
        if (folder.exists() && !folder.renameTo(retired)) {
            Log.w(TAG, "Could not remove $folder")
            set(pack, PackState.Failed(text(context, R.string.pack_remove_failed)))
        } else {
            delete(retired)
            set(pack, PackState.NotInstalled)
        }
    }

    private fun installedState(context: Context, pack: LanguagePack): PackState = when {
        mutableStates.value[pack.code] is PackState.Downloading -> mutableStates.value.getValue(pack.code)
        LanguagePacks.isInstalled(context, pack) -> PackState.Installed
        else -> PackState.NotInstalled
    }

    @Synchronized
    private fun set(pack: LanguagePack, state: PackState) {
        mutableStates.value = mutableStates.value + (pack.code to state)
    }

    // Under the same lock as cancel, so a late report cannot undo it.
    @Synchronized
    private fun setIfActive(job: Job, pack: LanguagePack, state: PackState) {
        if (job.isActive) set(pack, state)
    }

    private fun delete(file: File) {
        if (file.exists() && !file.deleteRecursively()) Log.w(TAG, "Could not delete $file")
    }
}
