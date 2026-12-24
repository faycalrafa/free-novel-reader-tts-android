package com.novelarrow.reader.playback

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.novelarrow.reader.R
import com.novelarrow.reader.data.export.AudioExportEngine
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Foreground service that runs audio export, text-to-MP3 synthesis, and file fusion/zipping
 * in the background with persistent progress notifications, cancellation, and share actions.
 */
class AudioExportService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    @Volatile private var isCancelled = false

    private val notifications = AudioExportNotifications(this)
    private val jobs = AudioExportJobs(this, notifications, _exportProgressState, _directShareEvent) { isCancelled }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AudioExportNotifications.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            ACTION_CANCEL -> {
                AppLogger.i(TAG, "Cancel action received")
                isCancelled = true
                activeJob?.cancel()
                _exportProgressState.value = ExportState.Idle
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_EXPORT_NOVEL -> {
                val novelId = intent.getStringExtra(EXTRA_NOVEL_ID) ?: return START_NOT_STICKY
                val startChap = intent.getIntExtra(EXTRA_START_CHAPTER, 0)
                val endChap = intent.getIntExtra(EXTRA_END_CHAPTER, Int.MAX_VALUE)
                val splitModeStr = intent.getStringExtra(EXTRA_SPLIT_MODE) ?: AudioExportEngine.SplitMode.BY_CHAPTER.name
                val splitMode = try { AudioExportEngine.SplitMode.valueOf(splitModeStr) } catch (_: Exception) { AudioExportEngine.SplitMode.BY_CHAPTER }
                val maxMinutes = intent.getIntExtra(EXTRA_MAX_MINUTES, 30)
                val speed = intent.getFloatExtra(EXTRA_SPEED, 1.0f)
                val formatStr = intent.getStringExtra(EXTRA_AUDIO_FORMAT) ?: AudioExportEngine.AudioExportFormat.MP3.name
                val audioFormat = try { AudioExportEngine.AudioExportFormat.valueOf(formatStr) } catch (_: Exception) { AudioExportEngine.AudioExportFormat.MP3 }
                val directShare = intent.getBooleanExtra(EXTRA_DIRECT_SHARE, false)

                startJob(AppText.get(R.string.playback_export_preparing)) { exportNovel(novelId, startChap, endChap, splitMode, maxMinutes, speed, audioFormat, directShare) }
            }
            ACTION_EXPORT_TEXT -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Shared_Text"
                val text = intent.getStringExtra(EXTRA_TEXT) ?: return START_NOT_STICKY
                val speed = intent.getFloatExtra(EXTRA_SPEED, 1.0f)
                val formatStr = intent.getStringExtra(EXTRA_AUDIO_FORMAT) ?: AudioExportEngine.AudioExportFormat.WAV.name
                val audioFormat = try { AudioExportEngine.AudioExportFormat.valueOf(formatStr) } catch (_: Exception) { AudioExportEngine.AudioExportFormat.WAV }
                val directShare = intent.getBooleanExtra(EXTRA_DIRECT_SHARE, false)

                startJob(AppText.get(R.string.playback_export_text_starting)) { exportText(title, text, speed, audioFormat, directShare) }
            }
            ACTION_FUSE_NOVEL -> {
                val novelId = intent.getStringExtra(EXTRA_NOVEL_ID) ?: return START_NOT_STICKY
                startJob(AppText.get(R.string.playback_export_fuse_starting)) { fuseNovel(novelId) }
            }
            ACTION_ZIP_NOVEL -> {
                val novelId = intent.getStringExtra(EXTRA_NOVEL_ID) ?: return START_NOT_STICKY
                startJob(AppText.get(R.string.playback_export_zip_starting)) { zipNovel(novelId) }
            }
        }

        return START_NOT_STICKY
    }

    private fun startJob(title: String, job: suspend AudioExportJobs.() -> Unit) {
        isCancelled = false
        startForeground(AudioExportNotifications.NOTIFICATION_ID, notifications.build(title, 0))
        activeJob = serviceScope.launch { jobs.job() }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    sealed class ExportState {
        object Idle : ExportState()
        data class Running(
            val title: String,
            val percent: Int,
            val statusText: String,
            val currentChapter: Int = 0,
            val totalChapters: Int = 0,
            val currentParagraph: Int = 0,
            val totalParagraphs: Int = 0
        ) : ExportState()
        data class Success(val files: List<File>) : ExportState()
    }

    companion object {
        private const val TAG = "AudioExportService"

        const val ACTION_CANCEL = "com.novelarrow.reader.export.ACTION_CANCEL"
        const val ACTION_EXPORT_NOVEL = "com.novelarrow.reader.export.ACTION_EXPORT_NOVEL"
        const val ACTION_EXPORT_TEXT = "com.novelarrow.reader.export.ACTION_EXPORT_TEXT"
        const val ACTION_FUSE_NOVEL = "com.novelarrow.reader.export.ACTION_FUSE_NOVEL"
        const val ACTION_ZIP_NOVEL = "com.novelarrow.reader.export.ACTION_ZIP_NOVEL"

        const val EXTRA_NOVEL_ID = "novel_id"
        const val EXTRA_START_CHAPTER = "start_chapter"
        const val EXTRA_END_CHAPTER = "end_chapter"
        const val EXTRA_SPLIT_MODE = "split_mode"
        const val EXTRA_MAX_MINUTES = "max_minutes"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_AUDIO_FORMAT = "audio_format"
        const val EXTRA_DIRECT_SHARE = "direct_share"

        data class DirectShareRequest(
            val file: File,
            val mimeType: String,
            val title: String
        )

        private val _exportProgressState = MutableStateFlow<ExportState>(ExportState.Idle)
        val exportProgressState: StateFlow<ExportState> = _exportProgressState.asStateFlow()

        private val _directShareEvent = MutableSharedFlow<DirectShareRequest>(extraBufferCapacity = 1)
        val directShareEvent: SharedFlow<DirectShareRequest> = _directShareEvent.asSharedFlow()

        fun cancelExport(context: Context) {
            val intent = Intent(context, AudioExportService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }

        fun startExportNovel(
            context: Context,
            novelId: String,
            startChap: Int = 0,
            endChap: Int = Int.MAX_VALUE,
            splitMode: AudioExportEngine.SplitMode = AudioExportEngine.SplitMode.BY_CHAPTER,
            maxMinutes: Int = 30,
            speed: Float = 1.0f,
            audioFormat: AudioExportEngine.AudioExportFormat = AudioExportEngine.AudioExportFormat.MP3,
            directShare: Boolean = false
        ) {
            val intent = Intent(context, AudioExportService::class.java).apply {
                action = ACTION_EXPORT_NOVEL
                putExtra(EXTRA_NOVEL_ID, novelId)
                putExtra(EXTRA_START_CHAPTER, startChap)
                putExtra(EXTRA_END_CHAPTER, endChap)
                putExtra(EXTRA_SPLIT_MODE, splitMode.name)
                putExtra(EXTRA_MAX_MINUTES, maxMinutes)
                putExtra(EXTRA_SPEED, speed)
                putExtra(EXTRA_AUDIO_FORMAT, audioFormat.name)
                putExtra(EXTRA_DIRECT_SHARE, directShare)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startExportText(
            context: Context,
            title: String,
            text: String,
            speed: Float = 1.0f,
            audioFormat: AudioExportEngine.AudioExportFormat = AudioExportEngine.AudioExportFormat.WAV,
            directShare: Boolean = false
        ) {
            val intent = Intent(context, AudioExportService::class.java).apply {
                action = ACTION_EXPORT_TEXT
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_SPEED, speed)
                putExtra(EXTRA_AUDIO_FORMAT, audioFormat.name)
                putExtra(EXTRA_DIRECT_SHARE, directShare)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startFuseNovel(context: Context, novelId: String) {
            val intent = Intent(context, AudioExportService::class.java).apply {
                action = ACTION_FUSE_NOVEL
                putExtra(EXTRA_NOVEL_ID, novelId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startZipNovel(context: Context, novelId: String) {
            val intent = Intent(context, AudioExportService::class.java).apply {
                action = ACTION_ZIP_NOVEL
                putExtra(EXTRA_NOVEL_ID, novelId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
