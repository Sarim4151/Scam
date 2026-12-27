package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

/**
 * Cross-Polarized Specular Killer ("Software CPL Filter").
 *
 * Approximates a circular polarizer by combining 2–3 aligned frames taken at slightly
 * different angles (~5–10° tilt). Because diffuse scene color is angle-invariant while
 * specular glare shifts sharply, taking the weighted lower luminance quantile suppresses
 * reflections on glass, water, and foliage without artificial darkening.
 */
object SoftwareCplFilter {

    fun suppressGlare(frames: List<Bitmap>, strength: Float = 0.75f): Bitmap? {
        if (frames.isEmpty()) return null
        val s = strength.coerceIn(0f, 1f)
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

        val refPixels = IntArray(count)
        ref.getPixels(refPixels, 0, w, 0, 0, w, h)
        if (safePairs.size == 1 || s <= 0.01f) {
            val copy = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            copy.setPixels(refPixels, 0, w, 0, 0, w, h)
            val firstPair = safePairs.first()
            if (firstPair.second !== firstPair.first && !firstPair.second.isRecycled) firstPair.second.recycle()
            return copy
        }

        val others = safePairs.drop(1).map { it.second }.filter { it.width == w && it.height == h }.map { bmp ->
            IntArray(count).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val outPixels = IntArray(count)

        for (i in 0 until count) {
            val base = refPixels[i]
            var best = base
            var bestLuma = luma(base)
            for (arr in others) {
                val p = arr[i]
                val l = luma(p)
                if (l < bestLuma) {
                    bestLuma = l
                    best = p
                }
            }
            val r = lerp(Color.red(base), Color.red(best), s)
            val g = lerp(Color.green(base), Color.green(best), s)
            val b = lerp(Color.blue(base), Color.blue(best), s)
            outPixels[i] = Color.argb(Color.alpha(base), r, g, b)
        }

        safePairs.forEach { (orig, bmp) ->
            if (bmp !== orig && !bmp.isRecycled) bmp.recycle()
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun luma(c: Int): Float =
        0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)

    private fun lerp(a: Int, b: Int, t: Float): Int =
        (a + (b - a) * t).roundToInt().coerceIn(0, 255)
}
