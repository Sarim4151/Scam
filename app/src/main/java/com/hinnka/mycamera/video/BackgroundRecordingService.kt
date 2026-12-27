package com.hinnka.mycamera.video

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.hinnka.mycamera.utils.PLog

/**
 * Crash-safe foreground service scaffold allowing long video recordings to remain alive
 * when the screen dims or the user briefly switches apps.
 */
class BackgroundRecordingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching {
            ensureChannel()
            startForeground(NOTIFICATION_ID, buildNotification())
        }.onFailure {
            PLog.w(TAG, "Unable to enter foreground recording mode: ${it.message}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Background Video Recording",
            NotificationManager.IMPORTANCE_LOW,
        )
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Recording video")
            .setContentText("Scam camera is recording in the background")
            .setOngoing(true)
            .build()

    companion object {
        private const val TAG = "BgRecordingService"
        private const val CHANNEL_ID = "scam_bg_recording"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.hinnka.mycamera.action.BG_RECORD_START"
        const val ACTION_STOP = "com.hinnka.mycamera.action.BG_RECORD_STOP"

        fun start(context: Context) {
            val intent = Intent(context, BackgroundRecordingService::class.java).apply { action = ACTION_START }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BackgroundRecordingService::class.java).apply { action = ACTION_STOP }
            runCatching { context.stopService(intent) }
        }
    }
}
