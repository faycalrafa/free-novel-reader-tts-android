package com.novelarrow.reader.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.novelarrow.reader.MainActivity
import com.novelarrow.reader.R
import com.novelarrow.reader.data.export.FileFusionManager
import com.novelarrow.reader.util.AppText
import java.io.File

/** The notifications of [AudioExportService]: progress with a cancel button, and the finished file to share. */
internal class AudioExportNotifications(private val service: Service) {

    fun build(title: String, percent: Int, text: String = ""): Notification {
        val cancelIntent = Intent(service, AudioExportService::class.java).apply {
            action = AudioExportService.ACTION_CANCEL
        }
        val cancelPending = PendingIntent.getService(
            service,
            201,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(service, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            service,
            202,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(service, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_toolbar)
            .setContentTitle(title)
            .setContentText(text.ifBlank { AppText.get(R.string.playback_export_running) })
            .setProgress(100, percent, percent == 0)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, AppText.get(R.string.common_cancel), cancelPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun update(title: String, percent: Int, text: String) {
        val nm = service.getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, build(title, percent, text))
    }

    fun showCompletion(title: String, content: String, fileToShare: File, mimeType: String) {
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)

        val shareIntent = FileFusionManager.createShareIntent(service, fileToShare, mimeType)
        val shareChooser = Intent.createChooser(shareIntent, AppText.get(R.string.playback_export_share)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val sharePending = PendingIntent.getActivity(
            service,
            203,
            shareChooser,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeNotification = NotificationCompat.Builder(service, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_toolbar)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setContentIntent(sharePending)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val nm = service.getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID + 1, completeNotification)
    }

    companion object {
        private const val CHANNEL_ID = "bookreader_export_channel"
        const val NOTIFICATION_ID = 3001

        /** Made again with the same id when the interface language changes: that renames it. */
        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    AppText.get(R.string.playback_export_channel),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = AppText.get(R.string.playback_export_channel_note)
                    setShowBadge(false)
                }
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(channel)
            }
        }
    }
}
