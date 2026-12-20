package com.hinnka.mycamera.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics as C
import android.hardware.camera2.CaptureResult as R
import java.nio.ByteOrder

/** A bounded green-channel sample in the actual sensor exposure domain. No rendering or DNG. */
internal data class NightSceneProbe(val iso: Int, val shutterNs: Long, val gain: Double,
    val minimumIso: Int, val maximumIso: Int, val minimumNs: Long, val maximumNs: Long) {
    companion object {
        fun measure(frame: CapturedPhotoFrame, captureEv: Float): NightSceneProbe? {
            val c = frame.characteristics ?: return null
            val r = frame.captureResult ?: return null
            val image = frame.image.image
            if (image.format != ImageFormat.RAW_SENSOR && image.format != ImageFormat.RAW10) return null
            val iso = r.get(R.SENSOR_SENSITIVITY) ?: return null
            val time = r.get(R.SENSOR_EXPOSURE_TIME) ?: return null
            val range = c.get(C.SENSOR_INFO_SENSITIVITY_RANGE) ?: return null
            val times = c.get(C.SENSOR_INFO_EXPOSURE_TIME_RANGE) ?: return null
            val cfa = c.get(C.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT) ?: return null
            if (cfa !in 0..3 || iso <= 0 || time <= 0) return null
            val black = c.get(C.SENSOR_BLACK_LEVEL_PATTERN) ?: return null
            val dynamic = r.get(R.SENSOR_DYNAMIC_BLACK_LEVEL)
            val white = r.get(R.SENSOR_DYNAMIC_WHITE_LEVEL) ?: c.get(C.SENSOR_INFO_WHITE_LEVEL) ?: return null
            val plane = image.planes.first(); val b = plane.buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val origin = b.position(); val values = ArrayList<Double>(768)
            for (gy in 0 until 24) for (gx in 0 until 32) {
                val y = ((gy + .5) * image.height / 24).toInt().coerceIn(0, image.height - 1)
                var x = ((gx + .5) * image.width / 32).toInt().coerceIn(0, image.width - 2)
                // Green is off-diagonal for RGGB/BGGR, diagonal for GRBG/GBRG.
                val greenParity = if (cfa == 0 || cfa == 3) 1 else 0
                if (((x + y) and 1) != greenParity) x++
                val code = if (image.format == ImageFormat.RAW10) {
                    val p = origin + y * plane.rowStride + (x / 4) * 5
                    if (p + 4 >= b.limit()) return null
                    ((b.get(p + x % 4).toInt() and 255) shl 2) or
                        ((b.get(p + 4).toInt() ushr (2 * (x % 4))) and 3)
                } else {
                    val p = origin + y * plane.rowStride + x * plane.pixelStride
                    if (p + 1 >= b.limit()) return null
                    b.getShort(p).toInt() and 65535
                }
                val pos = (y and 1) * 2 + (x and 1)
                val level = dynamic?.getOrNull(pos)?.toDouble() ?: black.getOffsetForIndex(x and 1, y and 1).toDouble()
                if (white <= level || !level.isFinite()) return null
                values.add(((code - level) / (white - level)).coerceIn(0.0, 1.0))
            }
            values.sort()
            val median = values[values.size / 2]; val p99 = values[(values.size * .99).toInt()]
            // A black median is common in very dark scenes. Only an entirely black upper
            // percentile lacks usable signal; otherwise the capture gain remains bounded.
            if (p99 <= 0.0) return null
            val gain = NightSceneMeteringPolicy.gain(median, p99, captureEv.toDouble())
            return NightSceneProbe(iso, time, gain, range.lower, range.upper, times.lower, times.upper)
        }
    }
}
