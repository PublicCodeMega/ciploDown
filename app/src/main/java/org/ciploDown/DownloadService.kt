package org.ciploDown

import android.app.*
import android.content.*
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.ReturnCode

class DownloadService : Service() {
    private val CHANNEL_ID = "YT2DOWN_CHANNEL"
    private val NOTIF_ID = 1001
    private var isCancelled = false

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_DOWNLOAD") {
            handleCancel()
            return START_NOT_STICKY
        }

        isCancelled = false
        val cmd = intent?.getStringExtra("cmd") ?: ""
        val title = intent?.getStringExtra("title") ?: "Video"
        val duration = intent?.getLongExtra("duration", 0L) ?: 0L

        startForeground(NOTIF_ID, createNotif(title, 0, duration == 0L, false))

        FFmpegKitConfig.enableLogCallback { logEntry ->
            if (!isCancelled) {
                sendUpdateLog(logEntry.message)
            }
        }

        FFmpegKitConfig.enableStatisticsCallback { stats ->
            if (duration > 0 && !isCancelled) {
                // Bug fix Hahahaha
                val progress = ((stats.time.toDouble() / (duration * 1000.0)) * 100).toInt().coerceIn(0, 99)
                val sizeMB = "%.1f MB".format(stats.size / (1024.0 * 1024.0))
                updateNotif(title, progress, sizeMB, false)
                sendUpdate(progress, "PROGRESS", sizeMB)
            }
        }

        FFmpegKit.executeAsync(cmd) { sess ->
            if (!isCancelled) {
                if (ReturnCode.isSuccess(sess.returnCode)) {
                    updateNotif(title, 100, "", true)
                    sendUpdate(100, "FINISHED", "")
                } else {
                    sendUpdate(-1, "CANCELLED", "")
                }
            }
            stopServiceGracefully()
        }
        return START_NOT_STICKY
    }

    private fun handleCancel() {
        isCancelled = true
        FFmpegKit.cancel()
        sendUpdate(-1, "CANCELLED", "")
        stopServiceGracefully()
    }

    private fun stopServiceGracefully() {
        FFmpegKitConfig.enableLogCallback(null)
        FFmpegKitConfig.enableStatisticsCallback(null)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIF_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun sendUpdateLog(message: String) {
        sendBroadcast(Intent("DOWNLOAD_UPDATE").apply {
            putExtra("type", "LOG")
            putExtra("message", "FFmpeg: $message")
            setPackage(packageName)
        })
    }

    private fun sendUpdate(valInt: Int, type: String, size: String) {
        sendBroadcast(Intent("DOWNLOAD_UPDATE").apply {
            putExtra("type", type)
            putExtra("value", valInt)
            putExtra("size", size)
            setPackage(packageName)
        })
    }

    private fun createNotif(t: String, p: Int, ind: Boolean, done: Boolean): Notification {
        val stopInt = Intent(this, DownloadService::class.java).apply { action = "STOP_DOWNLOAD" }
        val pStop = PendingIntent.getService(this, 0, stopInt, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (done) getString(R.string.notif_finished_title) else t)
            .setContentText(
                if (done) {
                    getString(R.string.notif_finished_msg)
                } else {
                    getString(R.string.downloading_status, p)
                }
            )
            .setOngoing(!done).setSilent(true).setOnlyAlertOnce(true).setProgress(100, p, ind)

        if (!done) builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.label_stop), pStop)
        return builder.build()
    }

    private fun updateNotif(t: String, p: Int, s: String, done: Boolean) {
        if (!isCancelled || done) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIF_ID, createNotif(t, p, false, done))
        }
    }

    override fun onBind(i: Intent?): IBinder? = null
}