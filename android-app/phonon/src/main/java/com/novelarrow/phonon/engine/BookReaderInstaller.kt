package com.novelarrow.phonon.engine

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import com.novelarrow.phonon.R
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
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface InstallState {
    data object Idle : InstallState
    data class Downloading(val progress: Float) : InstallState
    data class ReadyToInstall(val file: File) : InstallState
    data class Failed(@StringRes val messageRes: Int) : InstallState
}

/** Downloads BookReader from its latest release and hands it to Android's installer. */
object BookReaderInstaller {
    const val PACKAGE = "com.novelarrow.reader"
    private const val TAG = "BookReaderInstaller"
    private const val INFO_URL =
        "https://api.github.com/repos/faycalrafa/free-novel-reader-tts-android/releases/latest"
    private const val ASSET = "app-release.apk"
    private const val APK_FILE = "bookreader.apk"
    private const val TIMEOUT_MS = 15_000

    /** The APK of the latest release. [sha256] is null when GitHub gives no digest. */
    data class Release(val size: Long, val downloadUrl: String, val sha256: String?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow<InstallState>(InstallState.Idle)
    val state: StateFlow<InstallState> = mutableState.asStateFlow()
    private val mutableRelease = MutableStateFlow<Release?>(null)
    /** Known once asked for, so the size can be shown before downloading. */
    val release: StateFlow<Release?> = mutableRelease.asStateFlow()
    private var job: Job? = null // guarded by this

    fun parseRelease(json: String): Release? = try {
        val assets = JSONObject(json).getJSONArray("assets")
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name") == ASSET }
        val size = asset?.optLong("size") ?: 0L
        val url = asset?.optString("browser_download_url").orEmpty()
        val digest = asset?.optString("digest").orEmpty()
        if (size <= 0 || !url.startsWith("https://")) {
            Log.w(TAG, "The release has no usable $ASSET")
            null
        } else {
            Release(size, url, digest.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"))
        }
    } catch (e: JSONException) {
        Log.w(TAG, "Cannot read the release description", e)
        null
    }

    /** Whether [file] has the size and, when known, the digest the release states. */
    fun isIntact(file: File, release: Release): Boolean =
        file.length() == release.size &&
            (release.sha256 == null || sha256Of(file).equals(release.sha256, ignoreCase = true))

    /** Only BookReader signed like this app may be installed. */
    fun isTrusted(packageName: String?, signers: Set<String>, ownSigners: Set<String>): Boolean =
        packageName == PACKAGE && ownSigners.isNotEmpty() && signers == ownSigners

    fun refresh() {
        scope.launch { fetchRelease() }
    }

    /** In a folder of its own: the file provider shares folders, not single files. */
    fun downloadFile(context: Context): File = File(File(context.cacheDir, "bookreader"), APK_FILE)

    @Synchronized
    fun download(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        val previous = job
        mutableState.value = InstallState.Downloading(0f)
        job = scope.launch {
            // A cancelled download may still be writing the same file.
            previous?.join()
            val file = downloadFile(app)
            try {
                file.parentFile?.mkdirs()
                val target = fetchRelease()
                if (target == null) {
                    publish(InstallState.Failed(R.string.reader_unavailable))
                    return@launch
                }
                receive(target, file)
                val problem = check(app, file, target)
                if (problem == null) {
                    publish(InstallState.ReadyToInstall(file))
                } else {
                    delete(file)
                    publish(InstallState.Failed(problem))
                }
            } catch (e: CancellationException) {
                delete(file)
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "The download failed", e)
                delete(file)
                publish(InstallState.Failed(R.string.reader_download_failed))
            } catch (e: RuntimeException) {
                Log.w(TAG, "The download failed", e)
                delete(file)
                publish(InstallState.Failed(R.string.reader_download_failed))
            }
        }
    }

    @Synchronized
    fun cancel() {
        if (mutableState.value !is InstallState.Downloading) return
        job?.cancel()
        mutableState.value = InstallState.Idle
    }

    /** Forgets a finished or failed download, once BookReader is installed. */
    @Synchronized
    fun reset() {
        if (job?.isActive != true) mutableState.value = InstallState.Idle
    }

    /**
     * Opens the installer for [file]. Returns false after opening the setting that must allow it
     * first; call again on return.
     */
    fun install(context: Context, file: File): Boolean {
        try {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val own = Uri.parse("package:${context.packageName}")
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, own))
                return false
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            installFailed(e)
        } catch (e: IllegalArgumentException) {
            installFailed(e)
        } catch (e: SecurityException) {
            installFailed(e)
        }
        return true
    }

    @Synchronized
    private fun installFailed(e: Exception) {
        Log.w(TAG, "Cannot open the installer", e)
        mutableState.value = InstallState.Failed(R.string.reader_install_failed)
    }

    private fun CoroutineScope.receive(target: Release, file: File) {
        val connection = open(target.downloadUrl)
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var received = 0L
                    var percent = 0
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        if (received > target.size) throw IOException("More data than the release states")
                        output.write(buffer, 0, count)
                        val now = (received * 100 / target.size).toInt()
                        if (now != percent) {
                            percent = now
                            publish(InstallState.Downloading(now / 100f))
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(address: String): HttpURLConnection {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "PhononVoices-Android")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK || connection.url.protocol != "https") {
            connection.disconnect()
            throw IOException("The server answered $code")
        }
        return connection
    }

    private fun fetchRelease(): Release? = try {
        val connection = open(INFO_URL)
        try {
            parseRelease(connection.inputStream.bufferedReader().use { it.readText() })
                ?.also { mutableRelease.value = it }
        } finally {
            connection.disconnect()
        }
    } catch (e: IOException) {
        Log.w(TAG, "Cannot ask for the latest release", e)
        null
    }

    /** The message to show if [file] must not be installed. */
    private fun check(context: Context, file: File, target: Release): Int? {
        if (!isIntact(file, target)) {
            Log.w(TAG, "Size or digest of the download does not match")
            return R.string.reader_damaged
        }
        val manager = context.packageManager
        val downloaded = manager.getPackageArchiveInfo(file.path, signingFlags())
        val own = try {
            manager.getPackageInfo(context.packageName, signingFlags())
        } catch (e: PackageManager.NameNotFoundException) {
            Log.w(TAG, "Cannot read this app's own signature", e)
            null
        }
        if (!isTrusted(downloaded?.packageName, signersOf(downloaded), signersOf(own))) {
            Log.w(TAG, "The download is ${downloaded?.packageName} or signed with another key")
            return R.string.reader_untrusted
        }
        return null
    }

    // Some Android versions fill only the old field for an APK file, so ask for both.
    @Suppress("DEPRECATION")
    private fun signingFlags(): Int = PackageManager.GET_SIGNATURES or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0

    @Suppress("DEPRECATION")
    private fun signersOf(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val modern = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            null
        }
        return (modern ?: info.signatures).orEmpty().map { it.toCharsString() }.toSet()
    }

    /** Publishes a download's state, unless it was cancelled meanwhile. */
    private fun CoroutineScope.publish(state: InstallState) {
        synchronized(this@BookReaderInstaller) {
            ensureActive()
            mutableState.value = state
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

    private fun delete(file: File) {
        if (file.exists() && !file.delete()) Log.w(TAG, "Could not delete $file")
    }
}
