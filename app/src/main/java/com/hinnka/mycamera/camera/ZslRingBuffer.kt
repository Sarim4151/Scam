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
        val snapshot = DeviceCapabilityProfile.current()
        val avail = snapshot?.resources?.availMemBytes ?: (256L * 1024L * 1024L)
        if (snapshot?.resources?.lowMemory == true || (snapshot?.resources?.trimMemoryLevel ?: 0) >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            return 0
        }
        val frameBytes = estimatedFrameBytes().coerceAtLeast(1024L * 1024L)
        // Use up to 15% of available RAM, capped cleanly between 2 and 12 frames
        val budget = (avail * 0.15).toLong()
        return (budget / frameBytes).toInt().coerceIn(2, 12)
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
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            PLog.i(TAG, "Trimming ZSL ring buffer due to memory pressure level=$level")
            clear()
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
