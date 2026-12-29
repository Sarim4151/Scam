package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.media.Image
import android.os.Build
import com.hinnka.mycamera.utils.PLog
import java.util.ArrayDeque

/**
 * Zero-copy `HardwareBuffer` burst staging ring (Android 10+ / API 29+).
 * Keeps captured frames in GPU-shared memory instead of copying full 12–50 MP images
 * through Java heap `ByteArray` buffers, with strict RAM-pressure eviction and safe `close()`.
 */
class HardwareBufferBurstStaging(
    private val maxFrames: Int = 6,
) {
    data class StagedFrame(
        val timestampNs: Long,
        val width: Int,
        val height: Int,
        val buffer: HardwareBuffer,
    ) {
        /** Wraps this buffer as a zero-copy HARDWARE [Bitmap] without CPU pixel copies. */
        fun wrapAsHardwareBitmap(): Bitmap? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            if (buffer.isClosed) return null
            return runCatching {
                Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))
            }.getOrNull()
        }

        fun close() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !buffer.isClosed) {
                runCatching { buffer.close() }
            }
        }
    }

    private val lock = Any()
    private val ring = ArrayDeque<StagedFrame>(maxFrames.coerceIn(2, 12))

    /** Pushes a zero-copy [HardwareBuffer] from a Camera2 [Image] if supported by device/format. */
    fun pushFromImage(image: Image): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && res.lowMemory) {
            clear()
            return false
        }
        val hb = runCatching { image.hardwareBuffer }.getOrNull() ?: return false
        val ts: Long
        val w: Int
        val h: Int
        try {
            ts = image.timestamp
            w = image.width
            h = image.height
        } catch (t: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hb.isClosed) {
                runCatching { hb.close() }
            }
            return false
        }
        synchronized(lock) {
            while (ring.size >= maxFrames.coerceIn(2, 12)) {
                ring.removeFirst().close()
            }
            ring.addLast(
                StagedFrame(
                    timestampNs = ts,
                    width = w,
                    height = h,
                    buffer = hb,
                )
            )
        }
        return true
    }

    fun snapshotAndDrain(): List<StagedFrame> = synchronized(lock) {
        val list = ring.toList()
        ring.clear()
        list
    }

    fun size(): Int = synchronized(lock) { ring.size }

    fun clear() = synchronized(lock) {
        while (ring.isNotEmpty()) {
            runCatching { ring.removeFirst().close() }
                .onFailure { PLog.w(TAG, "HardwareBuffer close skipped: ${it.message}") }
        }
    }

    companion object {
        private const val TAG = "HwBufBurstStaging"
    }
}
