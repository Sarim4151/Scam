package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * Rolling-Shutter "Synthetic Global Shutter" Deskew helper.
 *
 * Uses gyroscope angular rates sampled during the CMOS row-readout interval to compute
 * per-row pixel shifts and straighten leaning verticals ("jello effect") in still photos.
 */
object RollingShutterDeskew {

    data class GyroSample(
        val timeMs: Float,
        val wxRadPerSec: Float,
        val wyRadPerSec: Float,
        val wzRadPerSec: Float,
    )

    data class RowShiftTable(
        val rowCount: Int,
        val dxPerRow: FloatArray,
        val dyPerRow: FloatArray,
    )

    /**
     * Integrates rotational velocity across the readout duration (`readoutMs`) centered
     * on the middle row so overall framing stays anchored.
     */
    fun buildRowShiftTable(
        imageHeight: Int,
        focalLengthPx: Float,
        readoutMs: Float,
        samples: List<GyroSample>,
    ): RowShiftTable {
        val h = imageHeight.coerceAtLeast(1)
        val dx = FloatArray(h)
        val dy = FloatArray(h)
        if (samples.isEmpty() || readoutMs <= 0f || focalLengthPx <= 0f) {
            return RowShiftTable(h, dx, dy)
        }

        val sorted = samples.sortedBy { it.timeMs }
        val midRow = h / 2f
        val avgWx = sorted.map { it.wxRadPerSec }.average().toFloat()
        val avgWy = sorted.map { it.wyRadPerSec }.average().toFloat()
        val dtSecPerRow = (readoutMs / 1000f) / h.toFloat()

        for (y in 0 until h) {
            val dt = (y - midRow) * dtSecPerRow
            dx[y] = (avgWy * dt * focalLengthPx).coerceIn(-64f, 64f)
            dy[y] = (avgWx * dt * focalLengthPx).coerceIn(-64f, 64f)
        }
        return RowShiftTable(h, dx, dy)
    }

    /**
     * Applies row-wise deskew displacement to [src], returning a newly allocated corrected copy.
     */
    fun applyDeskew(src: Bitmap, table: RowShiftTable): Bitmap {
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return src
        val safeSrc = if (src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false) ?: return src
        } else {
            src
        }
        val w = safeSrc.width
        val h = safeSrc.height
        val srcPixels = IntArray(w * h)
        val dstPixels = IntArray(w * h)
        safeSrc.getPixels(srcPixels, 0, w, 0, 0, w, h)

        val rows = minOf(h, table.rowCount)
        for (y in 0 until rows) {
            val shiftX = table.dxPerRow[y].roundToInt()
            val shiftY = table.dyPerRow[y].roundToInt()
            val srcY = (y + shiftY).coerceIn(0, h - 1)
            val dstRowOffset = y * w
            val srcRowOffset = srcY * w
            for (x in 0 until w) {
                val srcX = (x + shiftX).coerceIn(0, w - 1)
                dstPixels[dstRowOffset + x] = srcPixels[srcRowOffset + srcX]
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dstPixels, 0, w, 0, 0, w, h)
        if (safeSrc !== src && !safeSrc.isRecycled) safeSrc.recycle()
        return out
    }
}
