package com.novelarrow.reader.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.novelarrow.reader.MainActivity
import com.novelarrow.reader.R
import com.novelarrow.reader.data.repository.SettingsRepository
import com.novelarrow.reader.util.AppErrorBus
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

class QuickToolbarForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var settingsRepo: SettingsRepository
    private var isForegroundActive = false
    private var lastRenderedStateKey: String? = null

    override fun onCreate() {
        super.onCreate()
        settingsRepo = SettingsRepository(applicationContext)
        AppLogger.i(TAG, "QuickToolbarForegroundService created")
        createNotificationChannel(this)

        // Observe settings changes to update toolbar dynamically
        serviceScope.launch {
            settingsRepo.settingsFlow
                .map { it.quickToolbarSettings }
                .distinctUntilChanged()
                .collect {
                    updateForegroundNotification()
                }
        }

        // Observe playback state, progress, speed, and live sleep timer countdown
        serviceScope.launch {
            AudioPlaybackCoordinator.isPlayingState.collect {
                updateForegroundNotification()
            }
        }
        serviceScope.launch {
            AudioPlaybackCoordinator.playbackProgressState.collect {
                updateForegroundNotification()
            }
        }
        serviceScope.launch {
            AudioPlaybackCoordinator.currentSpeechRateState.collect {
                updateForegroundNotification()
            }
        }
        serviceScope.launch {
            AudioPlaybackCoordinator.sleepTimerRemainingSecondsState.collect {
                // Sleep timer ticks down every second while active
                updateForegroundNotification()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        isForegroundActive = false
        isForegroundRunning = false
        lastRenderedStateKey = null
        AppLogger.i(TAG, "QuickToolbarForegroundService destroyed")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_OR_UPDATE
        AppLogger.d(TAG, "onStartCommand received action: $action")

        when (action) {
            ACTION_STOP -> {
                AppLogger.i(TAG, "Stopping foreground toolbar service")
                isForegroundActive = false
                isForegroundRunning = false
                lastRenderedStateKey = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESTORE_TOOLBAR -> {
                // User swiped toolbar on Android 14+; re-check if user wanted it enabled
                val isEnabled = settingsRepo.settingsFlow.value.quickToolbarSettings.enabled
                if (isEnabled) {
                    AppLogger.d(TAG, "Restoring toolbar notification after swipe-dismiss on Android 14+")
                    lastRenderedStateKey = null
                    updateForegroundNotification()
                } else {
                    isForegroundActive = false
                    isForegroundRunning = false
                    lastRenderedStateKey = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            else -> {
                updateForegroundNotification()
            }
        }

        // START_STICKY tells Android to resurrect this service if killed by memory pressure
        return START_STICKY
    }

    private fun updateForegroundNotification() {
        try {
            val toolbarSettings = settingsRepo.settingsFlow.value.quickToolbarSettings

            if (!toolbarSettings.enabled) {
                AppLogger.d(TAG, "Toolbar disabled in preferences, stopping service")
                isForegroundActive = false
                isForegroundRunning = false
                lastRenderedStateKey = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }

            val isPlaying = AudioPlaybackCoordinator.isPlayingState.value
            val progress = AudioPlaybackCoordinator.playbackProgressState.value
            val speedText = formatSpeed(AudioPlaybackCoordinator.currentSpeechRateState.value)
            val sleepTimerText = AudioPlaybackCoordinator.formatSleepTimerForNotification()
            val progressText = formatChapterProgress(
                chapterIndex = progress.chapterIndex,
                totalChapters = progress.totalChapters,
                paragraphIndex = progress.currentParagraphIndex,
                totalParagraphs = progress.totalParagraphs
            )
            val stateKey = "$toolbarSettings|$isPlaying|$progressText|$speedText|$sleepTimerText"
            if (isForegroundActive && stateKey == lastRenderedStateKey) {
                return
            }

            val notification = buildToolbarNotification()

            if (!isForegroundActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundActive = true
                isForegroundRunning = true
            }

            // Force immediate layout pass in SystemUI
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.notify(NOTIFICATION_ID, notification)
            lastRenderedStateKey = stateKey

            val channel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                notificationManager?.getNotificationChannel(CHANNEL_ID)
            } else null
            val areNotifsEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
            val activeNotifList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                notificationManager?.activeNotifications?.map { "${it.id}:${it.notification.channelId}" } ?: emptyList()
            } else emptyList()

            AppLogger.d(
                TAG,
                "Toolbar notification updated: ID=$NOTIFICATION_ID on channel=$CHANNEL_ID | " +
                        "enabled=$areNotifsEnabled, importance=${channel?.importance}, " +
                        "activeNotifs=$activeNotifList"
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to start or update foreground toolbar: ${e.message}", e)
            AppErrorBus.postError(
                title = AppText.get(R.string.playback_toolbar_error),
                message = AppText.get(R.string.playback_toolbar_error_note, "${e.message}"),
                throwable = e
            )
        }
    }

    private fun buildToolbarNotification(): Notification {
        val appContext = applicationContext
        val toolbarSettings = settingsRepo.settingsFlow.value.quickToolbarSettings

        val isPlaying = AudioPlaybackCoordinator.isPlayingState.value
        val progress = AudioPlaybackCoordinator.playbackProgressState.value
        val currentSpeed = AudioPlaybackCoordinator.currentSpeechRateState.value
        val speedText = formatSpeed(currentSpeed)
        val sleepTimerText = AudioPlaybackCoordinator.formatSleepTimerForNotification()

        val progressText = formatChapterProgress(
            chapterIndex = progress.chapterIndex,
            totalChapters = progress.totalChapters,
            paragraphIndex = progress.currentParagraphIndex,
            totalParagraphs = progress.totalParagraphs
        )

        // 1. PendingIntents
        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            appContext, 10, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPausePendingIntent = createActionPendingIntent(appContext, 11, QuickToolbarReceiver.ACTION_TOOLBAR_PLAY_PAUSE)
        val speedPendingIntent = createActionPendingIntent(appContext, 12, QuickToolbarReceiver.ACTION_TOOLBAR_CYCLE_SPEED)
        val nextChapPendingIntent = createActionPendingIntent(appContext, 13, QuickToolbarReceiver.ACTION_TOOLBAR_NEXT_CHAP)
        val prevChapPendingIntent = createActionPendingIntent(appContext, 14, QuickToolbarReceiver.ACTION_TOOLBAR_PREV_CHAP)
        val siteNextPendingIntent = createActionPendingIntent(appContext, 15, QuickToolbarReceiver.ACTION_TOOLBAR_SITE_NEXT)
        val closePendingIntent = createActionPendingIntent(appContext, 16, QuickToolbarReceiver.ACTION_TOOLBAR_CLOSE)
        val sleepTimerPendingIntent = createActionPendingIntent(appContext, 17, QuickToolbarReceiver.ACTION_TOOLBAR_CYCLE_SLEEP_TIMER)

        // DeleteIntent for Android 14+ swipe rebound
        val deleteIntent = Intent(appContext, QuickToolbarForegroundService::class.java).apply {
            action = ACTION_RESTORE_TOOLBAR
        }
        val deletePendingIntent = PendingIntent.getService(
            appContext, 99, deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 2. Compact View RemoteViews
        val compactView = RemoteViews(appContext.packageName, R.layout.notification_quick_toolbar).apply {
            setTextViewText(R.id.tv_novel_title, progressText)
            setViewVisibility(R.id.tv_chapter_status, View.GONE)
            setTextViewText(R.id.btn_speed, speedText)
            setTextViewText(R.id.btn_sleep_timer, sleepTimerText)

            setImageViewResource(
                R.id.btn_play_pause,
                if (isPlaying) R.drawable.ic_toolbar_pause else R.drawable.ic_toolbar_play
            )

            describe(R.id.btn_prev_chap, R.id.btn_play_pause, R.id.btn_next_chap, R.id.btn_site_next, R.id.btn_close)

            setViewVisibility(R.id.btn_speed, if (toolbarSettings.showSpeedButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_sleep_timer, if (toolbarSettings.showSleepTimerButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_prev_chap, if (toolbarSettings.showPrevChapButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_play_pause, if (toolbarSettings.showPlayPauseButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_next_chap, if (toolbarSettings.showNextChapButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_site_next, if (toolbarSettings.showSiteNextButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_close, if (toolbarSettings.showCloseButton) View.VISIBLE else View.GONE)

            setOnClickPendingIntent(R.id.layout_toolbar_text, openAppPendingIntent)
            setOnClickPendingIntent(R.id.iv_toolbar_icon, openAppPendingIntent)
            setOnClickPendingIntent(R.id.btn_speed, speedPendingIntent)
            setOnClickPendingIntent(R.id.btn_sleep_timer, sleepTimerPendingIntent)
            setOnClickPendingIntent(R.id.btn_play_pause, playPausePendingIntent)
            setOnClickPendingIntent(R.id.btn_prev_chap, prevChapPendingIntent)
            setOnClickPendingIntent(R.id.btn_next_chap, nextChapPendingIntent)
            setOnClickPendingIntent(R.id.btn_site_next, siteNextPendingIntent)
            setOnClickPendingIntent(R.id.btn_close, closePendingIntent)
        }

        // 3. Expanded View RemoteViews
        val expandedView = RemoteViews(appContext.packageName, R.layout.notification_quick_toolbar_expanded).apply {
            setTextViewText(R.id.tv_novel_title_exp, progressText)
            setViewVisibility(R.id.tv_chapter_status_exp, View.GONE)
            setTextViewText(R.id.btn_speed_exp, speedText)
            setTextViewText(R.id.btn_sleep_timer_exp, sleepTimerText)

            setImageViewResource(
                R.id.btn_play_pause_exp,
                if (isPlaying) R.drawable.ic_toolbar_pause else R.drawable.ic_toolbar_play
            )

            describe(R.id.btn_prev_chap_exp, R.id.btn_play_pause_exp, R.id.btn_next_chap_exp, R.id.btn_site_next_exp, R.id.btn_close_exp)

            setViewVisibility(R.id.btn_speed_exp, if (toolbarSettings.showSpeedButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_sleep_timer_exp, if (toolbarSettings.showSleepTimerButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_prev_chap_exp, if (toolbarSettings.showPrevChapButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_play_pause_exp, if (toolbarSettings.showPlayPauseButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_next_chap_exp, if (toolbarSettings.showNextChapButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_site_next_exp, if (toolbarSettings.showSiteNextButton) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.btn_close_exp, if (toolbarSettings.showCloseButton) View.VISIBLE else View.GONE)

            setOnClickPendingIntent(R.id.tv_novel_title_exp, openAppPendingIntent)
            setOnClickPendingIntent(R.id.tv_chapter_status_exp, openAppPendingIntent)
            setOnClickPendingIntent(R.id.iv_toolbar_icon_exp, openAppPendingIntent)
            setOnClickPendingIntent(R.id.btn_speed_exp, speedPendingIntent)
            setOnClickPendingIntent(R.id.btn_sleep_timer_exp, sleepTimerPendingIntent)
            setOnClickPendingIntent(R.id.btn_play_pause_exp, playPausePendingIntent)
            setOnClickPendingIntent(R.id.btn_prev_chap_exp, prevChapPendingIntent)
            setOnClickPendingIntent(R.id.btn_next_chap_exp, nextChapPendingIntent)
            setOnClickPendingIntent(R.id.btn_site_next_exp, siteNextPendingIntent)
            setOnClickPendingIntent(R.id.btn_close_exp, closePendingIntent)
        }

        // Test inflate locally in this process before passing to SystemUI
        var useFallback = false
        try {
            val testParent = android.widget.FrameLayout(appContext)
            compactView.apply(appContext, testParent)
            expandedView.apply(appContext, testParent)
        } catch (t: Throwable) {
            AppLogger.e(TAG, "Local pre-inflation test failed for RemoteViews: ${t.message}", t)
            AppErrorBus.postError(
                title = AppText.get(R.string.playback_toolbar_layout_error),
                message = AppText.get(R.string.playback_toolbar_layout_error_note, "${t.message}"),
                throwable = t
            )
            useFallback = true
        }

        // 4. Notification Builder
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_toolbar)
            .setContentTitle(progressText)
            .setContentText("")
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setDeleteIntent(deletePendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        return if (!useFallback) {
            builder
                .setCustomContentView(compactView)
                .setCustomBigContentView(expandedView)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .build()
        } else {
            builder
                .addAction(
                    if (isPlaying) R.drawable.ic_toolbar_pause else R.drawable.ic_toolbar_play,
                    AppText.get(if (isPlaying) R.string.common_pause else R.string.common_play),
                    playPausePendingIntent
                )
                .build()
        }
    }

    /** The system fills the layouts in the phone's language, so the chosen one is set here. */
    private fun RemoteViews.describe(previous: Int, playPause: Int, next: Int, siteNext: Int, close: Int) {
        setContentDescription(previous, AppText.get(R.string.model_button_previous_chapter))
        setContentDescription(playPause, AppText.get(R.string.model_button_play_pause))
        setContentDescription(next, AppText.get(R.string.model_button_next_chapter))
        setContentDescription(siteNext, AppText.get(R.string.playback_toolbar_site_next))
        setContentDescription(close, AppText.get(R.string.playback_toolbar_close))
    }

    private fun createActionPendingIntent(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, QuickToolbarReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // buildToolbarNotification uses formatSpeed and AudioPlaybackCoordinator.formatSleepTimerForNotification()

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "QuickToolbarFGS"
        const val CHANNEL_ID = "novel_quick_toolbar_channel_v4"
        const val NOTIFICATION_ID = 2001

        @Volatile
        var isForegroundRunning: Boolean = false

        const val ACTION_START_OR_UPDATE = "com.novelarrow.reader.ACTION_START_OR_UPDATE_TOOLBAR"
        const val ACTION_STOP = "com.novelarrow.reader.ACTION_STOP_TOOLBAR"
        const val ACTION_RESTORE_TOOLBAR = "com.novelarrow.reader.ACTION_RESTORE_TOOLBAR"

        /** Made again with the same id when the interface language changes: that renames it. */
        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return

                // Delete obsolete low-importance channels if they exist
                try {
                    manager.deleteNotificationChannel("novel_quick_toolbar_channel")
                    manager.deleteNotificationChannel("novel_quick_toolbar_channel_v2")
                    manager.deleteNotificationChannel("novel_quick_toolbar_channel_v3")
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Could not delete the old toolbar channels: ${e.message}", e)
                }

                val name = AppText.get(R.string.playback_toolbar_channel)
                val desc = AppText.get(R.string.playback_toolbar_channel_note)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    name,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = desc
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }

        internal fun formatChapterProgress(
            chapterIndex: Int,
            totalChapters: Int,
            paragraphIndex: Int = 0,
            totalParagraphs: Int = 0
        ): String {
            val current = chapterIndex + 1
            val chapText = if (totalChapters > 0) {
                "$current/$totalChapters"
            } else {
                "$current"
            }
            if (totalParagraphs > 0) {
                val curPara = (paragraphIndex + 1).coerceAtMost(totalParagraphs)
                val pct = ((curPara.toDouble() / totalParagraphs) * 100).toInt()
                return "$chapText • ¶ $curPara/$totalParagraphs ($pct%)"
            }
            return chapText
        }

        internal fun formatSpeed(rate: Float): String {
            val formatted = String.format(Locale.US, "%.2f", rate).trimEnd('0')
            return AppText.get(R.string.common_speed, if (formatted.endsWith('.')) "${formatted}0" else formatted)
        }

        internal fun formatSleepTimer(mins: Int, remainingSecs: Int): String {
            return if (mins <= 0 || remainingSecs <= 0) {
                AppText.get(R.string.playback_toolbar_timer_off)
            } else {
                val m = remainingSecs / 60
                val s = remainingSecs % 60
                if (m >= 60) {
                    val h = m / 60
                    val remM = m % 60
                    "⏱ $h:${remM.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
                } else {
                    "⏱ $m:${s.toString().padStart(2, '0')}"
                }
            }
        }
    }
}
