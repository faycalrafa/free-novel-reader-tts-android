package com.novelarrow.phonon.engine

import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException

/** Picks the native library this phone's processor can run. */
object CpuSupport {
    private const val TAG = "CpuSupport"
    private const val FAST = "ptts_ffi"
    private const val BASE = "ptts_ffi_base"
    private val REQUIRED = listOf("asimddp", "asimdhp")

    fun libraryName(
        abi: String = Build.SUPPORTED_ABIS.first(),
        cpuInfo: String = readCpuInfo(),
    ): String {
        if (abi != "arm64-v8a") return FAST
        // Empty means the file could not be read: the base library runs on every arm64 phone.
        val lacking = cpuInfo.isEmpty() || cpuInfo.lineSequence()
            .filter { it.startsWith("Features") }
            .any { line ->
                val features = line.substringAfter(':').trim().split(Regex("\\s+"))
                !features.containsAll(REQUIRED)
            }
        return if (lacking) BASE else FAST
    }

    private fun readCpuInfo(): String = try {
        File("/proc/cpuinfo").readText()
    } catch (e: IOException) {
        Log.w(TAG, "Cannot read /proc/cpuinfo", e)
        ""
    }
}
