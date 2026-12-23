package com.novelarrow.reader.car

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import com.novelarrow.reader.util.AppLogger
import java.security.MessageDigest

/**
 * Entry point of the car pages. A car host (AutoDroid, Android Auto) binds it, so it can start in a
 * process where no activity has ever run: nothing here may rely on MainActivity.
 */
class BookReaderCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        val builder = HostValidator.Builder(applicationContext)
        gearheadDigests().forEach { builder.addAllowedHost(GEARHEAD_PACKAGE, it) }
        AUTODROID_PACKAGES.forEach { builder.addAllowedHost(it, AUTODROID_DIGEST) }
        return builder.build().also(::logCaller)
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        AppLogger.i(TAG, "Session for ${hostInfo?.packageName}, display type ${sessionInfo.displayType}")
        return CarSession()
    }

    override fun onDestroy() {
        AppLogger.i(TAG, "Car service destroyed")
        super.onDestroy()
    }

    /** Google's Android Auto certificates, from the list the library ships ("digest, package"). */
    private fun gearheadDigests(): List<String> =
        resources.getStringArray(androidx.car.app.R.array.hosts_allowlist_sample)
            .map { entry -> entry.split(',').map(String::trim) }
            .filter { it.size == 2 && it[1] == GEARHEAD_PACKAGE }
            .map { it[0] }

    /**
     * The library asks for the validator while it handles the host's handshake call, so the binder
     * caller is that host. It refuses unknown hosts itself but never says so in the app's own log.
     */
    private fun logCaller(validator: HostValidator) {
        val callers = packageManager.getPackagesForUid(Binder.getCallingUid()).orEmpty()
        for (caller in callers) {
            val digest = certificateDigest(caller)
            val known = validator.allowedHosts[caller].orEmpty()
            if (digest != null && digest in known) {
                AppLogger.i(TAG, "Host accepted: $caller")
            } else {
                AppLogger.w(TAG, "Host not on the allow list: $caller, certificate SHA-256 $digest")
            }
        }
    }

    private fun certificateDigest(packageName: String): String? = try {
        val signature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.signingCertificateHistory?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            packageInfo(packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
        signature?.let { cert ->
            MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }
    } catch (e: PackageManager.NameNotFoundException) {
        AppLogger.w(TAG, "Cannot read the certificate of $packageName", e)
        null
    }

    private fun packageInfo(packageName: String, flags: Int): PackageInfo =
        packageManager.getPackageInfo(packageName, flags)

    private companion object {
        const val TAG = "CarService"
        const val GEARHEAD_PACKAGE = "com.google.android.projection.gearhead"

        /** BaiDroidAuto (AutoDroid built in) and standalone AutoDroid. */
        val AUTODROID_PACKAGES = listOf("com.starfirger.BaiDroidAuto", "com.starForger.AutoDroid")

        /** Certificate of BaiDroidAuto 4.5.2. Another signer is refused, and logged above. */
        const val AUTODROID_DIGEST = "a24600a612dc44fbaba6cd583cf91199effe7460f6306846d76da912225a0a1a"
    }
}
