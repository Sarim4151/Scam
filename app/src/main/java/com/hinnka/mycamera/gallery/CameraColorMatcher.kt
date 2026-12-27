package com.hinnka.mycamera.gallery

import android.graphics.Bitmap
import android.graphics.Color
import com.hinnka.mycamera.raw.ChromacalCcmCalibrator
import kotlin.math.roundToInt

/**
 * camera-match inspired cross-camera color matching utility.
 *
 * Samples paired quantile/grid color patches from a [source] bitmap and a [reference]
 * bitmap, fits a D65-neutral 3x3 CCM via [ChromacalCcmCalibrator], and applies the
 * matched color transform with optional blend strength.
 */
object CameraColorMatcher {

    fun fitMatchMatrix(source: Bitmap, reference: Bitmap, grid: Int = 8): FloatArray {
        val g = grid.coerceIn(4, 16)
        val srcSamples = sampleGridRgb(source, g)
        val refSamples = sampleGridRgb(reference, g)
        if (srcSamples.size < 3 || refSamples.size < 3) {
            return floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        }
        return ChromacalCcmCalibrator.fitNeutralCcm(srcSamples, refSamples, ridgeLambda = 1e-2f)
    }

    fun applyMatrix(src: Bitmap, ccm: FloatArray, strength: Float = 0.85f): Bitmap {
        if (src.isRecycled || src.width <= 0 || src.height <= 0 || ccm.size < 9) return src
        val safe = if (src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false) ?: return src
        } else {
            src
        }
        val w = safe.width
        val h = safe.height
        val pixels = IntArray(w * h)
        safe.getPixels(pixels, 0, w, 0, 0, w, h)
        val s = strength.coerceIn(0f, 1f)

        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c) / 255f
            val g = Color.green(c) / 255f
            val b = Color.blue(c) / 255f
            val mr = ccm[0] * r + ccm[1] * g + ccm[2] * b
            val mg = ccm[3] * r + ccm[4] * g + ccm[5] * b
            val mb = ccm[6] * r + ccm[7] * g + ccm[8] * b
            val nr = ((r + (mr - r) * s) * 255f).roundToInt().coerceIn(0, 255)
            val ng = ((g + (mg - g) * s) * 255f).roundToInt().coerceIn(0, 255)
            val nb = ((b + (mb - b) * s) * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = Color.argb(Color.alpha(c), nr, ng, nb)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
        if (safe !== src && !safe.isRecycled) safe.recycle()
        return out
    }

    private fun sampleGridRgb(bmp: Bitmap, grid: Int): List<FloatArray> {
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return emptyList()
        val safe = if (bmp.config == Bitmap.Config.HARDWARE) {
            bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        } else {
            bmp
        }
        val scaled = Bitmap.createScaledBitmap(safe, grid, grid, true)
        val pixels = IntArray(grid * grid)
        scaled.getPixels(pixels, 0, grid, 0, 0, grid, grid)
        if (scaled !== safe && !scaled.isRecycled) scaled.recycle()
        if (safe !== bmp && !safe.isRecycled) safe.recycle()
        return pixels.map { c ->
            floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        }
    }
}
