package com.novelarrow.reader.util

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel {
    DEBUG, INFO, WARN, ERROR
}

data class LogItem(
    val id: Long,
    val timestampMillis: Long,
    val timeFormatted: String,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val stackTrace: String? = null
)

object AppLogger {

    private const val MAX_LOGS = 1000
    private const val RETENTION_WINDOW_MS = 60 * 60 * 1000L // 60 minutes retention
    const val ERROR_RETENTION_WINDOW_MS = PersistentErrorLogStore.RETENTION_48H_MS
    private const val MAX_PERSISTED_ERRORS = PersistentErrorLogStore.MAX_PERSISTED_ERRORS
    private val idCounter = AtomicLong(0)
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var initialized = false

    private val _logsState = MutableStateFlow<List<LogItem>>(emptyList())
    val logsState: StateFlow<List<LogItem>> = _logsState.asStateFlow()

    fun initialize(context: Context) {
        PersistentErrorLogStore.init(context.filesDir)
        if (!initialized) {
            initialized = true
            ioScope.launch {
                val persisted = PersistentErrorLogStore.loadAndPrune()
                if (persisted.isEmpty()) return@launch
                val restoredItems = persisted.map { entry ->
                    LogItem(
                        id = idCounter.incrementAndGet(),
                        timestampMillis = entry.timestampMillis,
                        timeFormatted = formatTime(entry.timestampMillis),
                        level = LogLevel.ERROR,
                        tag = entry.tag,
                        message = entry.message,
                        stackTrace = entry.stackTrace
                    )
                }
                val now = System.currentTimeMillis()
                _logsState.update { current ->
                    val existingKeys = current
                        .map { Triple(it.timestampMillis, it.tag, it.message) }
                        .toHashSet()
                    val dedupedRestored = restoredItems.filter { item ->
                        existingKeys.add(Triple(item.timestampMillis, item.tag, item.message))
                    }
                    purgeAndCap(current + dedupedRestored, now)
                }
            }
        }
    }

    private fun formatTime(timestampMillis: Long): String =
        SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timestampMillis))

    internal fun purgeAndCap(items: List<LogItem>, nowMillis: Long): List<LogItem> {
        val errorCutoff = nowMillis - ERROR_RETENTION_WINDOW_MS
        val liveCutoff = nowMillis - RETENTION_WINDOW_MS
        val sorted = items.sortedByDescending { it.timestampMillis }
        val keptErrors = sorted
            .filter { it.level == LogLevel.ERROR && it.timestampMillis >= errorCutoff }
            .take(MAX_PERSISTED_ERRORS)
        val remainingBudget = (MAX_LOGS - keptErrors.size).coerceAtLeast(0)
        val keptLive = sorted
            .filter { it.level != LogLevel.ERROR && it.timestampMillis >= liveCutoff }
            .take(remainingBudget)
        return (keptErrors + keptLive).sortedByDescending { it.timestampMillis }
    }

    fun d(tag: String, message: String, t: Throwable? = null) {
        Log.d(tag, message, t)
        record(LogLevel.DEBUG, tag, message, t)
    }

    fun i(tag: String, message: String, t: Throwable? = null) {
        Log.i(tag, message, t)
        record(LogLevel.INFO, tag, message, t)
    }

    fun w(tag: String, message: String, t: Throwable? = null) {
        Log.w(tag, message, t)
        record(LogLevel.WARN, tag, message, t)
    }

    fun e(tag: String, message: String, t: Throwable? = null) {
        Log.e(tag, message, t)
        record(LogLevel.ERROR, tag, message, t)
    }

    private fun record(level: LogLevel, tag: String, message: String, t: Throwable?) {
        val now = System.currentTimeMillis()
        val timeStr = formatTime(now)
        val stackStr = t?.let { getStackTraceString(it) }

        val item = LogItem(
            id = idCounter.incrementAndGet(),
            timestampMillis = now,
            timeFormatted = timeStr,
            level = level,
            tag = tag,
            message = message,
            stackTrace = stackStr
        )

        _logsState.update { current ->
            purgeAndCap(listOf(item) + current, now)
        }

        if (level == LogLevel.ERROR) {
            ioScope.launch {
                PersistentErrorLogStore.appendSync(
                    PersistedErrorEntry(
                        timestampMillis = now,
                        tag = tag,
                        message = message,
                        stackTrace = stackStr,
                        isCrash = false
                    )
                )
            }
        }
    }

    fun recordFatalCrashSync(tag: String, message: String, throwable: Throwable) {
        Log.e(tag, message, throwable)
        val now = System.currentTimeMillis()
        val timeStr = formatTime(now)
        val stackStr = getStackTraceString(throwable)

        val item = LogItem(
            id = idCounter.incrementAndGet(),
            timestampMillis = now,
            timeFormatted = timeStr,
            level = LogLevel.ERROR,
            tag = tag,
            message = message,
            stackTrace = stackStr
        )

        PersistentErrorLogStore.appendSync(
            PersistedErrorEntry(
                timestampMillis = now,
                tag = tag,
                message = message,
                stackTrace = stackStr,
                isCrash = true
            )
        )

        _logsState.update { current ->
            purgeAndCap(listOf(item) + current, now)
        }
    }

    fun clear() {
        _logsState.value = emptyList()
        ioScope.launch {
            PersistentErrorLogStore.clear()
        }
    }

    suspend fun dumpSystemLogcat(): Int = withContext(Dispatchers.IO) {
        var addedCount = 0
        try {
            val pid = Process.myPid().toString()
            val command = arrayOf("logcat", "-d", "-v", "time", "--pid=$pid")
            val process = Runtime.getRuntime().exec(command)
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val lines = reader.readLines()
            process.destroy()

            val now = System.currentTimeMillis()
            val newItems = mutableListOf<LogItem>()

            for (line in lines.takeLast(300)) {
                if (line.isBlank()) continue
                val level = when {
                    line.contains(" E/") || line.contains(" E ") -> LogLevel.ERROR
                    line.contains(" W/") || line.contains(" W ") -> LogLevel.WARN
                    line.contains(" I/") || line.contains(" I ") -> LogLevel.INFO
                    else -> LogLevel.DEBUG
                }
                newItems.add(
                    LogItem(
                        id = idCounter.incrementAndGet(),
                        timestampMillis = now,
                        timeFormatted = formatTime(now),
                        level = level,
                        tag = "SystemLogcat",
                        message = line
                    )
                )
                addedCount++
            }

            _logsState.update { current ->
                // Newest system items first
                (newItems.reversed() + current).take(MAX_LOGS)
            }
        } catch (e: Exception) {
            e("AppLogger", "Failed to dump system logcat: ${e.message}", e)
        }
        addedCount
    }

    fun formatForExport(appVersion: String): String {
        val sb = StringBuilder()
        sb.appendLine("=== BookReader Debug Logs ===")
        sb.appendLine("App Version: $appVersion")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
        sb.appendLine("Exported At: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        sb.appendLine("Total Entries: ${_logsState.value.size}")
        sb.appendLine("Retention: 60m live logs | 48h persisted errors & crashes")
        sb.appendLine("------------------------------------")

        for (item in _logsState.value) {
            val levelChar = item.level.name.first()
            sb.appendLine("[${item.timeFormatted}] $levelChar/${item.tag}: ${item.message}")
            if (!item.stackTrace.isNullOrBlank()) {
                sb.appendLine(item.stackTrace)
            }
        }
        return sb.toString()
    }

    fun getStackTraceString(t: Throwable): String {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        t.printStackTrace(pw)
        pw.flush()
        return sw.toString()
    }
}
