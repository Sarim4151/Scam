package com.hinnka.mycamera.camera

import android.content.ComponentCallbacks2
import com.hinnka.mycamera.utils.PLog
import java.util.ArrayDeque
import kotlin.math.abs

/**
 * Toggleable continuous Zero-Shutter-Lag (ZSL) ring buffer keeping recent RAW/YUV frames
 * in RAM. Capacity scales dynamically with [DeviceCapabilityProfile] free memory and frees
 * immediately under [onTrimMemory].
 */
class ZslRingBuffer<T>(
    private val estimatedFrameBytes: () -> Long,
    private val onEvict: (T) -> Unit = {},
) {
    data class Entry<T>(
        val timestampNs: Long,
        val payload: T,
    )

    private val queue = ArrayDeque<Entry<T>>()
    @Volatile var enabled: Boolean = false
        private set

    @Synchronized
    fun setEnabled(enable: Boolean) {
        enabled = enable
        if (!enable) clear()
    }

    fun maxCapacity(): Int {
        val res = DeviceCapabilityProfile.current()?.resources ?: return 4
        if (res.lowMemory || res.trimMemoryLevel >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            return 0
        }
        val frameBytes = estimatedFrameBytes().coerceAtLeast(1L)
        val budgetBytes = (res.availMemBytes * 15L) / 100L
        val rawCap = (budgetBytes / frameBytes).coerceAtMost(12L).toInt()
        val cap = when {
            res.backoffScale <= 0.25f -> 0
            res.backoffScale < 1.0f -> minOf(rawCap, 4)
            else -> minOf(rawCap, 12)
        }
        return cap.coerceAtLeast(0)
    }

    @Synchronized
    fun pushFrame(timestampNs: Long, payload: T) {
        if (!enabled) {
            onEvict(payload)
            return
        }
        val cap = maxCapacity()
        if (cap <= 0) {
            onEvict(payload)
            clear()
            return
        }
        while (queue.size >= cap) {
            queue.pollFirst()?.let { onEvict(it.payload) }
        }
        queue.addLast(Entry(timestampNs, payload))
    }

    /**
     * Returns and removes the buffered frame closest to [tapTimestampNs] so pressing the
     * shutter captures the exact moment the user tapped.
     */
    @Synchronized
    fun captureNearestToTap(tapTimestampNs: Long): Entry<T>? {
        if (queue.isEmpty()) return null
        var best: Entry<T>? = null
        var bestDelta = Long.MAX_VALUE
        for (entry in queue) {
            val delta = abs(entry.timestampNs - tapTimestampNs)
            if (delta < bestDelta) {
                bestDelta = delta
                best = entry
            }
        }
        if (best != null) {
            queue.remove(best)
        }
        return best
    }

    @Synchronized
    fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                PLog.d(TAG, "Trim memory critical ($level): clearing ZSL ring buffer")
                clear()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                val cap = maxCapacity().coerceAtMost(2)
                while (queue.size > cap) {
                    queue.pollFirst()?.let { onEvict(it.payload) }
                }
            }
        }
    }

    @Synchronized
    fun clear() {
        while (queue.isNotEmpty()) {
            queue.pollFirst()?.let { onEvict(it.payload) }
        }
    }

    @Synchronized
    fun size(): Int = queue.size

    companion object {
        private const val TAG = "ZslRingBuffer"
    }
}
