package com.novelarrow.reader.data.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** The published build of the Phonon Voices app, as described by `phonon-engine.json`. */
data class EngineRelease(
    val versionName: String,
    val versionCode: Long,
    val size: Long,
    val sha256: String,
    val downloadUrl: String
)

sealed interface PhononEngineStatus {
    data class NotInstalled(val release: EngineRelease?) : PhononEngineStatus
    data class Installed(val versionName: String) : PhononEngineStatus
    data class UpdateAvailable(val release: EngineRelease) : PhononEngineStatus
    data class Downloading(val progress: Float) : PhononEngineStatus
    data class ReadyToInstall(val file: File) : PhononEngineStatus
    data class Failed(val message: String) : PhononEngineStatus
}

/** Finds, downloads and installs the Phonon Voices speech engine app. */
object PhononEngineManager {
    private const val TAG = "PhononEngineManager"
    const val PACKAGE = "com.novelarrow.phonon"
    const val INFO_URL =
        "https://github.com/faycalrafa/free-novel-reader-tts-android/releases/latest/download/phonon-engine.json"
    private const val APK_FILE = "phonon-engine.apk"
    private const val CHECK_INTERVAL_MS = 60 * 60 * 1000L
    private const val DAMAGED = "The download is damaged. Please try again."
    private const val UNAVAILABLE =
        "Phonon Voices is not available right now. Check your connection and try again."
    private const val DOWNLOAD_FAILED = "The download failed. Check your connection and try again."
    private const val INSTALL_FAILED = "The installer could not be opened. Please try again."

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _status = MutableStateFlow<PhononEngineStatus>(PhononEngineStatus.NotInstalled(null))
    val status: StateFlow<PhononEngineStatus> = _status.asStateFlow()

    @Volatile private var release: EngineRelease? = null
    @Volatile private var checkedAt = 0L
    @Volatile private var downloadedCode = 0L
    private var downloadJob: Job? = null

    fun parseRelease(json: String): EngineRelease? {
        return try {
            val data = JSONObject(json)
            val versionName = data.optString("versionName")
            val versionCode = data.optLong("versionCode")
            val size = data.optLong("size")
            val sha256 = data.optString("sha256")
            val apk = data.optString("apk")
            if (versionName.isBlank() || versionCode <= 0 || size <= 0 || sha256.isBlank() ||
                apk.isBlank() || apk.contains('/')
            ) {
                AppLogger.w(TAG, "Engine release description is incomplete")
                return null
            }
            val downloadUrl = "${INFO_URL.substringBeforeLast('/')}/$apk"
            EngineRelease(versionName, versionCode, size, sha256, downloadUrl)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Could not read the engine release description", e)
            null
        }
    }

    fun resolve(installedCode: Long?, installedName: String?, release: EngineRelease?): PhononEngineStatus = when {
        installedCode == null -> PhononEngineStatus.NotInstalled(release)
        release != null && release.versionCode > installedCode -> PhononEngineStatus.UpdateAvailable(release)
        else -> PhononEngineStatus.Installed(installedName.orEmpty())
    }

    suspend fun refresh(context: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        publish(installedInfo(context.applicationContext))
        val now = System.currentTimeMillis()
        if (!force && now - checkedAt < CHECK_INTERVAL_MS) return@withContext
        fetchRelease()?.let {
            checkedAt = now
            release = it
            publish(installedInfo(context.applicationContext))
        }
    }

    @Synchronized
    private fun publish(info: PackageInfo?) {
        val code = info?.let { versionCodeOf(it) }
        when (_status.value) {
            is PhononEngineStatus.Downloading -> return
            is PhononEngineStatus.ReadyToInstall -> if (code == null || code < downloadedCode) return
            else -> Unit
        }
        _status.value = resolve(code, info?.versionName, release)
    }

    private fun installedInfo(context: Context): PackageInfo? = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
    } catch (e: PackageManager.NameNotFoundException) {
        AppLogger.d(TAG, "Phonon Voices is not installed: ${e.message}")
        null
    }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private fun fetchRelease(): EngineRelease? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(INFO_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 15000
                setRequestProperty("User-Agent", "BookReaderPro-Android")
            }
            if (connection.responseCode !in 200..299) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            parseRelease(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            AppLogger.w(TAG, "Could not check for Phonon Voices: ${e.message}", e)
            null
        } finally {
            connection?.disconnect()
        }
    }

    @Synchronized
    fun download(context: Context) {
        if (downloadJob?.isActive == true) return
        val appContext = context.applicationContext
        val previous = downloadJob
        _status.value = PhononEngineStatus.Downloading(0f)
        downloadJob = scope.launch {
            // A cancelled download may still be closing the same file.
            previous?.join()
            try {
                // Asked again each time: a newer build replaces the file behind the same address.
                val target = fetchRelease()?.also { release = it }
                if (target == null) {
                    finish(PhononEngineStatus.Failed(UNAVAILABLE))
                    return@launch
                }
                var lastPercent = 0
                val file = AppUpdateManager.downloadApk(
                    downloadUrl = target.downloadUrl,
                    expectedSize = target.size,
                    context = appContext,
                    fileName = APK_FILE
                ) { read, total ->
                    val percent = if (total > 0) (read * 100 / total).toInt().coerceIn(0, 100) else 0
                    if (percent != lastPercent) {
                        lastPercent = percent
                        progress(this, percent / 100f)
                    }
                }
                if (!sha256Of(file).equals(target.sha256, ignoreCase = true)) {
                    AppLogger.w(TAG, "Checksum of the downloaded engine does not match")
                    if (!file.delete()) AppLogger.w(TAG, "Could not delete the damaged download")
                    finish(PhononEngineStatus.Failed(DAMAGED))
                    return@launch
                }
                downloadedCode = target.versionCode
                finish(PhononEngineStatus.ReadyToInstall(file))
                withContext(Dispatchers.Main) { install(appContext, file) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Phonon Voices download failed: ${e.message}", e)
                finish(PhononEngineStatus.Failed(DOWNLOAD_FAILED))
            }
        }
    }

    /** Publishes a download state, unless this download was cancelled meanwhile. */
    @Synchronized
    private fun CoroutineScope.finish(state: PhononEngineStatus) {
        ensureActive()
        _status.value = state
    }

    @Synchronized
    private fun progress(job: CoroutineScope, fraction: Float) {
        job.ensureActive()
        _status.value = PhononEngineStatus.Downloading(fraction)
    }

    fun cancel(context: Context) {
        synchronized(this) {
            if (_status.value !is PhononEngineStatus.Downloading) return
            downloadJob?.cancel()
            _status.value = PhononEngineStatus.NotInstalled(release)
        }
        val appContext = context.applicationContext
        scope.launch { publish(installedInfo(appContext)) }
    }

    fun install(context: Context, file: File) {
        try {
            if (AppUpdateManager.canRequestPackageInstalls(context)) {
                AppUpdateManager.installApk(context, file)
            } else {
                AppUpdateManager.openInstallPermissionSettings(context)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Could not open the installer: ${e.message}", e)
            _status.value = PhononEngineStatus.Failed(INSTALL_FAILED)
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
