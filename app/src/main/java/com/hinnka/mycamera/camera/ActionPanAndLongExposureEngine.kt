package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import com.hinnka.mycamera.nativebridge.RustImageEngine
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * GCam `long_exp` / `action_pan`-inspired computational motion engine:
 * - [averageLongExposure]: silky-water / crowd-smoothing temporal average across aligned frames
 * - [renderActionPan]: preserves sharp subject core while applying directional motion blur to the background.
 */
object ActionPanAndLongExposureEngine {

    /** Averages 2+ equal-sized ARGB bitmaps cleanly for silky-water / light-smoothing long exposure. */
    fun averageLongExposure(frames: List<Bitmap>): Bitmap? {
        if (frames.isEmpty()) return null
        val ref = frames.firstOrNull { !it.isRecycled && it.width >= 2 && it.height >= 2 } ?: return null
        val w = ref.width
        val h = ref.height
        val nLong = w.toLong() * h.toLong()
        if (w < 2 || h < 2 || nLong <= 0L || nLong > 12_000_000L) return null
        val n = nLong.toInt()
        val accR = FloatArray(n)
        val accG = FloatArray(n)
        val accB = FloatArray(n)
        val row = IntArray(n)
        var used = 0

        for (bmp in frames) {
            if (bmp.isRecycled || bmp.width != w || bmp.height != h) continue
            bmp.getPixels(row, 0, w, 0, 0, w, h)
            for (i in 0 until n) {
                val c = row[i]
                accR[i] += ((c shr 16) and 0xFF).toFloat()
                accG[i] += ((c shr 8) and 0xFF).toFloat()
                accB[i] += (c and 0xFF).toFloat()
            }
            used++
        }
        if (used <= 0) return null
        val inv = 1f / used.toFloat()
        val outPx = IntArray(n) { i ->
            val r = (accR[i] * inv).roundToInt().coerceIn(0, 255)
            val g = (accG[i] * inv).roundToInt().coerceIn(0, 255)
            val b = (accB[i] * inv).roundToInt().coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        // Subtle chroma speckle cleanup on smooth water/skies
        RustImageEngine.removeHotPixelsAndCleanChromaInPlace(outPx, w, h, hotThreshold = 44f)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPx, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Applies a fast horizontal/vertical Action Pan blur outside a soft central/subject ellipse,
     * giving moving subjects a dynamic GCam-style background streak effect.
     */
    fun renderActionPan(
        source: Bitmap,
        subjectCenterX: Float = 0.5f,
        subjectCenterY: Float = 0.5f,
        subjectRadius: Float = 0.24f,
        blurRadiusPx: Int = 14,
        horizontal: Boolean = true,
    ): Bitmap? {
        if (source.isRecycled || source.width < 8 || source.height < 8) return null
        val w = source.width
        val h = source.height
        val nLong = w.toLong() * h.toLong()
        if (nLong <= 0L || nLong > 16_800_000L) return null
        val n = nLong.toInt()
        val src = IntArray(n)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(n)
        val rad = blurRadiusPx.coerceIn(4, 36)
        val cx = subjectCenterX.coerceIn(0.1f, 0.9f) * w
        val cy = subjectCenterY.coerceIn(0.1f, 0.9f) * h
        val rx = (subjectRadius.coerceIn(0.1f, 0.5f) * w).coerceAtLeast(1f)
        val ry = (subjectRadius.coerceIn(0.1f, 0.5f) * h * 1.25f).coerceAtLeast(1f)

        for (y in 0 until h) {
            val dyNorm = (y - cy) / ry
            val rowOff = y * w
            for (x in 0 until w) {
                val dxNorm = (x - cx) / rx
                val dist = dxNorm * dxNorm + dyNorm * dyNorm
                val mask = ((dist - 0.55f) / 0.85f).coerceIn(0f, 1f)
                if (mask <= 0.02f) {
                    out[rowOff + x] = src[rowOff + x]
                    continue
                }
                var sr = 0
                var sg = 0
                var sb = 0
                var cnt = 0
                val step = (rad / 6).coerceAtLeast(1)
                var k = -rad
                while (k <= rad) {
                    val sx = if (horizontal) (x + k).coerceIn(0, w - 1) else x
                    val sy = if (horizontal) y else (y + k).coerceIn(0, h - 1)
                    val c = src[sy * w + sx]
                    sr += (c shr 16) and 0xFF
                    sg += (c shr 8) and 0xFF
                    sb += c and 0xFF
                    cnt++
                    k += step
                }
                val orig = src[rowOff + x]
                val orR = (orig shr 16) and 0xFF
                val orG = (orig shr 8) and 0xFF
                val orB = orig and 0xFF
                val bR = sr / cnt
                val bG = sg / cnt
                val bB = sb / cnt
                val r = (orR + (bR - orR) * mask).roundToInt().coerceIn(0, 255)
                val g = (orG + (bG - orG) * mask).roundToInt().coerceIn(0, 255)
                val b = (orB + (bB - orB) * mask).roundToInt().coerceIn(0, 255)
                out[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }
}
