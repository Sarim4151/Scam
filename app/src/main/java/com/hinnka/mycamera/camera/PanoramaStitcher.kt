package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import com.hinnka.mycamera.nativebridge.RustImageEngine
import kotlin.math.roundToInt

/**
 * Snap Camera HDR `libjni_mosaic`-inspired lightweight panorama stitcher.
 * Uses the existing parallel Rust SAD aligner (`alignTranslationSad`) with smooth
 * linear feather blending across consecutive horizontal or vertical frames.
 */
object PanoramaStitcher {

    fun stitch(
        frames: List<Bitmap>,
        horizontal: Boolean = true,
        maxSearchShiftPx: Int = 96,
    ): Bitmap? {
        val valid = frames.filter { !it.isRecycled && it.width >= 32 && it.height >= 32 }
        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first().copy(Bitmap.Config.ARGB_8888, false)

        val w = valid.first().width
        val h = valid.first().height
        if (valid.any { it.width != w || it.height != h }) return null

        // Estimate pairwise shift on downscaled thumbnails for fast memory-safe alignment
        val scale = (maxOf(w, h) / 320f).coerceAtLeast(1f)
        val tw = (w / scale).roundToInt().coerceAtLeast(16)
        val th = (h / scale).roundToInt().coerceAtLeast(16)
        val maxThumbShift = (maxSearchShiftPx / scale).roundToInt()
            .coerceAtMost((minOf(tw, th) / 2 - 8).coerceAtLeast(8))
            .coerceIn(8, 64)

        val offsetsX = IntArray(valid.size)
        val offsetsY = IntArray(valid.size)
        var prevThumb = Bitmap.createScaledBitmap(valid[0], tw, th, true)
        var prevPx = IntArray(tw * th).also { prevThumb.getPixels(it, 0, tw, 0, 0, tw, th) }
        try {
            for (i in 1 until valid.size) {
                val curThumb = Bitmap.createScaledBitmap(valid[i], tw, th, true)
                val curPx = IntArray(tw * th).also { curThumb.getPixels(it, 0, tw, 0, 0, tw, th) }
                // alignTranslationSad finds (dx, dy) minimizing |prev[y,x] - cur[y+dy,x+dx]|, so negate to place cur on canvas
                val shift = RustImageEngine.alignTranslationSad(prevPx, curPx, tw, th, maxShift = maxThumbShift)
                    ?: (if (horizontal) -(tw / 3) to 0 else 0 to -(th / 3))
                val dx = -(shift.first * scale).roundToInt()
                val dy = -(shift.second * scale).roundToInt()
                offsetsX[i] = offsetsX[i - 1] + dx
                offsetsY[i] = offsetsY[i - 1] + dy
                if (valid.none { it === prevThumb } && !prevThumb.isRecycled) prevThumb.recycle()
                prevThumb = curThumb
                prevPx = curPx
            }
        } finally {
            if (valid.none { it === prevThumb } && !prevThumb.isRecycled) prevThumb.recycle()
        }

        val minX = offsetsX.minOrNull() ?: 0
        val minY = offsetsY.minOrNull() ?: 0
        for (i in offsetsX.indices) {
            offsetsX[i] -= minX
            offsetsY[i] -= minY
        }
        val outW = ((offsetsX.maxOrNull() ?: 0) + w).coerceIn(w, 8192)
        val outH = ((offsetsY.maxOrNull() ?: 0) + h).coerceIn(h, 8192)
        if (outW.toLong() * outH.toLong() > 24_000_000L) return null

        val outPx = IntArray(outW * outH)
        val weight = FloatArray(outW * outH)
        val framePx = IntArray(w * h)
        val feather = (minOf(w, h) * 0.12f).coerceIn(12f, 96f)

        for (i in valid.indices) {
            valid[i].getPixels(framePx, 0, w, 0, 0, w, h)
            val ox = offsetsX[i]
            val oy = offsetsY[i]
            for (y in 0 until h) {
                val dy = oy + y
                if (dy !in 0 until outH) continue
                val wy = (minOf(y, h - 1 - y) / feather).coerceIn(0.05f, 1f)
                val dstRow = dy * outW
                val srcRow = y * w
                for (x in 0 until w) {
                    val dx = ox + x
                    if (dx !in 0 until outW) continue
                    val wx = (minOf(x, w - 1 - x) / feather).coerceIn(0.05f, 1f)
                    val fw = wx * wy
                    val idx = dstRow + dx
                    val c = framePx[srcRow + x]
                    val prevW = weight[idx]
                    if (prevW <= 0f) {
                        outPx[idx] = c
                        weight[idx] = fw
                    } else {
                        val inv = 1f / (prevW + fw)
                        val old = outPx[idx]
                        val r = ((((old shr 16) and 0xFF) * prevW + ((c shr 16) and 0xFF) * fw) * inv).roundToInt().coerceIn(0, 255)
                        val g = ((((old shr 8) and 0xFF) * prevW + ((c shr 8) and 0xFF) * fw) * inv).roundToInt().coerceIn(0, 255)
                        val b = (((old and 0xFF) * prevW + (c and 0xFF) * fw) * inv).roundToInt().coerceIn(0, 255)
                        outPx[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        weight[idx] = prevW + fw
                    }
                }
            }
        }
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPx, 0, outW, 0, 0, outW, outH)
        }
    }
}
