package com.hinnka.mycamera.video

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock

/**
 * Adaptive Thermal Frame-Rate Guard: polls [PowerManager.getThermalHeadroom] (API 30+)
 * at most once every 3s and signals when heavy preview/video GL post-effects should
 * temporarily throttle to prevent frame drops during long 4K shoots.
 */
object ThermalPostProcessGuard {
    private const val POLL_INTERVAL_MS = 3_000L
    private const val THROTTLE_THRESHOLD = 0.90f

    @Volatile
    private var lastPollMs: Long = 0L

    @Volatile
    private var cachedHeadroom: Float = 0f

    @Volatile
    var throttled: Boolean = false
        private set

    @Synchronized
    fun update(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val now = SystemClock.elapsedRealtime()
        if (lastPollMs > 0L && now - lastPollMs < POLL_INTERVAL_MS) return throttled
        lastPollMs = now
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return throttled
        val h = runCatching { pm.getThermalHeadroom(10) }.getOrNull() ?: return throttled
        if (h.isNaN() || h.isInfinite() || h < 0f) return throttled
        cachedHeadroom = h
        throttled = h >= THROTTLE_THRESHOLD
        return throttled
    }

    fun currentHeadroom(): Float = cachedHeadroom
}
