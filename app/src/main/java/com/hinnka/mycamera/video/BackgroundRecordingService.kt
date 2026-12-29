package com.hinnka.mycamera.video

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hinnka.mycamera.R
import com.hinnka.mycamera.utils.PLog

/**
 * Android 16 (targetSdk 36) compliant Foreground Service that keeps active video
 * recording alive safely if the user briefly switches apps or locks the screen.
 */
class BackgroundRecordingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Scam Camera")
            .setContentText("Recording video in background…")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            var mask = 0
            if (hasCam) mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (hasMic) mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            mask
        } else 0
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && fgsType == 0) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
                stopSelf()
                return START_NOT_STICKY
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure {
            PLog.w(TAG, "Unable to enter foreground for background recording: ${it.message}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Background Video Recording",
            NotificationManager.IMPORTANCE_LOW,
        )
        mgr.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "BgRecordingService"
        private const val CHANNEL_ID = "scam_bg_video_rec"
        private const val NOTIFICATION_ID = 23041

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, BackgroundRecordingService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, BackgroundRecordingService::class.java))
            }
        }
    }
}
