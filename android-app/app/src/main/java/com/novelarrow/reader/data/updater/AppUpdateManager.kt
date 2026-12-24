package com.novelarrow.reader.data.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import android.util.Log
import com.novelarrow.reader.R
import com.novelarrow.reader.util.AppText
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class UpdateInfo(
    val tagName: String,
    val title: String,
    val body: String,
    val apkName: String,
    val downloadUrl: String,
    val apkSize: Long,
    val htmlUrl: String
) {
    val formattedSize: String
        get() {
            if (apkSize <= 0) return ""
            val mb = apkSize.toDouble() / (1024.0 * 1024.0)
            return AppText.get(R.string.browser_size_mb, "%.1f".format(Locale.US, mb))
        }
}

sealed interface CheckUpdateResult {
    data class UpdateAvailable(val updateInfo: UpdateInfo) : CheckUpdateResult
    data class UpToDate(val currentVersion: String) : CheckUpdateResult
    data class Error(val message: String, val throwable: Throwable? = null) : CheckUpdateResult
}

sealed interface SignatureCompatibility {
    object Compatible : SignatureCompatibility
    data class Mismatch(
        val installedFingerprint: String,
        val archiveFingerprint: String
    ) : SignatureCompatibility
    data class Unknown(val reason: String) : SignatureCompatibility
}

object AppUpdateManager {
    private const val TAG = "AppUpdateManager"
    const val DEFAULT_REPO_OWNER = "faycalrafa"
    const val DEFAULT_REPO_NAME = "free-novel-reader-tts-android"

    /**
     * Checks the GitHub Releases API for a newer version than currentVersion.
     */
    suspend fun checkForUpdate(
        currentVersion: String,
        repoOwner: String = DEFAULT_REPO_OWNER,
        repoName: String = DEFAULT_REPO_NAME
    ): CheckUpdateResult = withContext(Dispatchers.IO) {
        try {
            val endpoint = "https://api.github.com/repos/$repoOwner/$repoName/releases"
            Log.d(TAG, "Checking update at $endpoint (current: $currentVersion)")

            val url = URL(endpoint)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "BookReaderPro-Android")
            }

            val responseCode = connection.responseCode
            Log.d(TAG, "GitHub API response code: $responseCode")

            if (responseCode !in 200..299) {
                val errorBody = try {
                    connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                } catch (e: Exception) {
                    ""
                }
                Log.w(TAG, "GitHub error stream: $errorBody")

                val errorMessage = when {
                    responseCode == HttpURLConnection.HTTP_NOT_FOUND ->
                        AppText.get(R.string.data_update_no_releases)
                    responseCode == 403 && (errorBody.contains("rate limit", ignoreCase = true) || errorBody.contains("API rate limit", ignoreCase = true)) ->
                        AppText.get(R.string.data_update_rate_limit)
                    else ->
                        AppText.get(R.string.data_update_server_error, responseCode, connection.responseMessage.orEmpty())
                }
                return@withContext CheckUpdateResult.Error(errorMessage)
            }

            val responseJson = connection.inputStream.bufferedReader().use { it.readText() }
            val release = parseReleaseJson(responseJson, repoOwner, repoName)
                ?: return@withContext CheckUpdateResult.Error(AppText.get(R.string.data_update_unreadable))

            Log.d(TAG, "Found latest release: ${release.tagName}, APK: ${release.apkName}")

            val isNewer = isNewerVersion(currentVersion, release.tagName)
            if (!isNewer) {
                Log.d(TAG, "Current version ($currentVersion) is up-to-date with remote (${release.tagName})")
                return@withContext CheckUpdateResult.UpToDate(currentVersion)
            }

            if (release.downloadUrl.isBlank()) {
                return@withContext CheckUpdateResult.Error(AppText.get(R.string.data_update_no_apk, release.tagName))
            }

            CheckUpdateResult.UpdateAvailable(release)
        } catch (e: java.net.UnknownHostException) {
            Log.e(TAG, "UnknownHostException checking update: ${e.message}")
            CheckUpdateResult.Error(AppText.get(R.string.data_update_offline), e)
        } catch (e: Exception) {
            Log.e(TAG, "Exception checking update: [${e::class.java.name}] ${e.message}")
            CheckUpdateResult.Error(AppText.get(R.string.data_update_failed), e)
        }
    }

    /**
     * Parses GitHub release JSON safely into UpdateInfo using org.json.JSONObject.
     */
    fun parseReleaseJson(
        jsonString: String,
        repoOwner: String = DEFAULT_REPO_OWNER,
        repoName: String = DEFAULT_REPO_NAME
    ): UpdateInfo? {
        return try {
            val trimmed = jsonString.trim()
            val json = if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                if (array.length() == 0) return null
                array.getJSONObject(0)
            } else {
                JSONObject(trimmed)
            }
            val tagName = json.optString("tag_name", "").ifBlank { return null }
            val name = json.optString("name", "").ifBlank { tagName }
            val body = json.optString("body", "").ifBlank { AppText.get(R.string.data_update_no_notes) }
            val htmlUrl = json.optString("html_url", "https://github.com/$repoOwner/$repoName/releases/tag/$tagName")

            val assets = json.optJSONArray("assets")
            var apkName = ""
            var downloadUrl = ""
            var apkSize = 0L

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", true) && !assetName.startsWith("phonon", true)) {
                        apkName = assetName
                        downloadUrl = asset.optString("browser_download_url", "")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            UpdateInfo(
                tagName = tagName,
                title = name,
                body = body,
                apkName = apkName,
                downloadUrl = downloadUrl,
                apkSize = apkSize,
                htmlUrl = htmlUrl
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error in parseReleaseJson", e)
            null
        }
    }

    /**
     * True if the remote release tag is newer than the installed version.
     * A pre-release (`5.0.0-beta.1`) is older than the stable release with the same numbers (`5.0.0`).
     */
    fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
        val (currentCore, currentPre) = splitVersion(currentVersion)
        val (latestCore, latestPre) = splitVersion(latestTag)

        for (i in 0 until maxOf(currentCore.size, latestCore.size)) {
            val cmp = compareTokens(latestCore.getOrElse(i) { "0" }, currentCore.getOrElse(i) { "0" })
            if (cmp != 0) return cmp > 0
        }

        if (latestPre.isEmpty() || currentPre.isEmpty()) return latestPre.isEmpty() && currentPre.isNotEmpty()
        for (i in 0 until minOf(currentPre.size, latestPre.size)) {
            val cmp = compareTokens(latestPre[i], currentPre[i])
            if (cmp != 0) return cmp > 0
        }
        return latestPre.size > currentPre.size
    }

    /** Splits `v5.0.0-beta.1` into its release parts and its pre-release parts. */
    private fun splitVersion(version: String): Pair<List<String>, List<String>> {
        val clean = version.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        fun parts(text: String) = text.split('.', '-', '_').filter { it.isNotEmpty() }
        return parts(clean.substringBefore('-')) to parts(clean.substringAfter('-', ""))
    }

    /** Numbers compare as numbers and come before words, as in semantic versioning. */
    private fun compareTokens(a: String, b: String): Int {
        val numA = a.toLongOrNull()
        val numB = b.toLongOrNull()
        return when {
            numA != null && numB != null -> numA.compareTo(numB)
            numA != null -> -1
            numB != null -> 1
            else -> a.compareTo(b, ignoreCase = true)
        }
    }

    /**
     * Downloads the APK file into app's cache directory (cacheDir/updates) with progress updates.
     * Follows HTTP 301/302/307 redirects (required for GitHub release downloads).
     */
    suspend fun downloadApk(
        downloadUrl: String,
        expectedSize: Long,
        context: Context,
        fileName: String = "update-latest.apk",
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { it.delete() }

        val targetFile = File(updatesDir, fileName)

        var currentUrl = downloadUrl
        var redirectCount = 0
        val maxRedirects = 5
        var connection: HttpURLConnection

        while (true) {
            val url = URL(currentUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "BookReaderPro-Android")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 || code == 308
            ) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location != null && redirectCount < maxRedirects) {
                    currentUrl = location
                    redirectCount++
                    continue
                }
            }
            break
        }

        if (connection.responseCode !in 200..299) {
            throw IOException("Download failed with HTTP ${connection.responseCode}: ${connection.responseMessage}")
        }

        val totalBytes = if (connection.contentLengthLong > 0) connection.contentLengthLong else expectedSize
        var bytesReadSoFar = 0L
        val buffer = ByteArray(8192)

        try {
            connection.inputStream.use { input ->
                targetFile.outputStream().use { output ->
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                        bytesReadSoFar += read
                        onProgress(bytesReadSoFar, totalBytes)
                    }
                }
            }
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        } finally {
            connection.disconnect()
        }

        targetFile
    }

    /**
     * Copies a downloaded APK file to a custom URI selected by the user.
     */
    suspend fun copyApkToUri(context: Context, sourceApk: File, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val copied = context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                sourceApk.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: 0L
            copied > 0L
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Checks if the app is allowed to request package installs on Android 8.0+.
     */
    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    /**
     * Launches system settings screen to allow installing unknown apps.
     */
    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }
    }

    /**
     * Triggers the system package installer via FileProvider.
     */
    fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            throw FileNotFoundException("APK file not found: ${apkFile.absolutePath}")
        }

        val authority = "${context.packageName}.fileprovider"
        val apkUri = FileProvider.getUriForFile(context, authority, apkFile)

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }

        context.startActivity(installIntent)
    }

    /**
     * Gets the currently installed application version name.
     */
    fun getInstalledVersionName(context: Context): String {
        return try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pInfo.versionName ?: "5.3.0"
        } catch (e: Exception) {
            Log.w(TAG, "Failed retrieving package info for version: ${e.message}", e)
            "5.3.0"
        }
    }

    /**
     * Converts a certificate raw byte array into an uppercase colon-separated SHA-256 fingerprint string.
     */
    fun certToSha256(certBytes: ByteArray): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val digest = md.digest(certBytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    /**
     * Retrieves the SHA-256 signing certificate fingerprint of the currently installed application.
     */
    fun getInstalledSigningCertificateFingerprint(context: Context): String? {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                val signingInfo = packageInfo.signingInfo
                if (signingInfo != null) {
                    if (signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners
                    } else {
                        signingInfo.signingCertificateHistory
                    }
                } else {
                    null
                }
            } else {
                @Suppress("DEPRECATION")
                val packageInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                packageInfo.signatures
            }

            signatures?.firstOrNull()?.let { certToSha256(it.toByteArray()) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query installed signing certificate fingerprint", e)
            null
        }
    }

    /**
     * Retrieves the SHA-256 signing certificate fingerprint from a downloaded APK archive file.
     */
    fun getArchiveSigningCertificateFingerprint(context: Context, apkFile: File): String? {
        return try {
            if (!apkFile.exists()) return null
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }

            val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return null

            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = archiveInfo.signingInfo
                if (signingInfo != null) {
                    if (signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners
                    } else {
                        signingInfo.signingCertificateHistory
                    }
                } else {
                    @Suppress("DEPRECATION")
                    archiveInfo.signatures
                }
            } else {
                @Suppress("DEPRECATION")
                archiveInfo.signatures
            }

            signatures?.firstOrNull()?.let { certToSha256(it.toByteArray()) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query archive signing certificate fingerprint: ${apkFile.absolutePath}", e)
            null
        }
    }

    /**
     * Verifies that the downloaded APK signature matches the installed package signature.
     * Prevents INSTALL_FAILED_UPDATE_INCOMPATIBLE by warning the user beforehand.
     */
    fun checkSignatureCompatibility(context: Context, apkFile: File): SignatureCompatibility {
        if (!apkFile.exists()) {
            return SignatureCompatibility.Unknown("APK file does not exist: ${apkFile.absolutePath}")
        }

        val installedFingerprint = getInstalledSigningCertificateFingerprint(context)
            ?: return SignatureCompatibility.Compatible // Fallback to system package installer

        val archiveFingerprint = getArchiveSigningCertificateFingerprint(context, apkFile)
            ?: return SignatureCompatibility.Compatible // Fallback to system package installer

        return if (installedFingerprint.equals(archiveFingerprint, ignoreCase = true)) {
            SignatureCompatibility.Compatible
        } else {
            SignatureCompatibility.Mismatch(
                installedFingerprint = installedFingerprint,
                archiveFingerprint = archiveFingerprint
            )
        }
    }
}
