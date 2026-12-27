package com.hinnka.mycamera.gallery

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

/**
 * Virtual ND "Motion Brush" (Selective Time Exposure).
 *
 * Uses per-pixel temporal variance across aligned burst frames to selectively blend
 * high-motion regions (silky water, light streaks, crowds) while keeping static or
 * protected regions razor-sharp from the anchor frame.
 */
object VirtualNdMotionBrush {

    /**
     * @param freezeMotionWhenLowVariance true = blur moving water/crowds while keeping static crisp.
     * @param varianceThreshold normalized luma variance threshold (0.001f..0.05f).
     */
    fun merge(
        frames: List<Bitmap>,
        varianceThreshold: Float = 0.008f,
        blurStrength: Float = 0.85f,
    ): Bitmap? {
        if (frames.isEmpty()) return null
        val safePairs = frames.mapNotNull { orig ->
            if (orig.isRecycled || orig.width <= 0 || orig.height <= 0) return@mapNotNull null
            val safe = if (orig.config == Bitmap.Config.HARDWARE) {
                orig.copy(Bitmap.Config.ARGB_8888, false) ?: return@mapNotNull null
            } else {
                orig
            }
            orig to safe
        }
        if (safePairs.isEmpty()) return null
        val ref = safePairs.first().second
        val w = ref.width
        val h = ref.height
        val count = w * h
        val arrays = safePairs.map { it.second }.filter { it.width == w && it.height == h }.map { bmp ->
            IntArray(count).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        }
        if (arrays.size < 2) {
            safePairs.forEach { (orig, bmp) ->
                if (bmp !== orig && !bmp.isRecycled) bmp.recycle()
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(arrays.first(), 0, w, 0, 0, w, h)
            }
        }

        val out = IntArray(count)
        val n = arrays.size.toFloat()
        val thresh = varianceThreshold.coerceAtLeast(1e-4f)
        val strength = blurStrength.coerceIn(0f, 1f)

        for (i in 0 until count) {
            var rSum = 0f
            var gSum = 0f
            var bSum = 0f
            var lSum = 0f
            var lSqSum = 0f
            for (arr in arrays) {
                val c = arr[i]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val l = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                rSum += r
                gSum += g
                bSum += b
                lSum += l
                lSqSum += l * l
            }
            val meanL = lSum / n
            val variance = (lSqSum / n - meanL * meanL).coerceAtLeast(0f)
            val mask = smoothstep(thresh * 0.4f, thresh * 2.2f, variance) * strength

            val base = arrays[0][i]
            val rAvg = rSum / n
            val gAvg = gSum / n
            val bAvg = bSum / n
            val nr = (Color.red(base) * (1f - mask) + rAvg * mask).roundToInt().coerceIn(0, 255)
            val ng = (Color.green(base) * (1f - mask) + gAvg * mask).roundToInt().coerceIn(0, 255)
            val nb = (Color.blue(base) * (1f - mask) + bAvg * mask).roundToInt().coerceIn(0, 255)
            out[i] = Color.argb(Color.alpha(base), nr, ng, nb)
        }

        safePairs.forEach { (orig, bmp) ->
            if (bmp !== orig && !bmp.isRecycled) bmp.recycle()
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
