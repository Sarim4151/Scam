package com.hinnka.mycamera.gallery

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.log2

/**
 * Computes per-channel RGB highlight clipping percentages and estimated dynamic range (EV stops)
 * for display inside Gallery EXIF / photo info cards using row-strided sampling (low RAM).
 */
data class ExifClippingStats(
    val redClipPct: Float,
    val greenClipPct: Float,
    val blueClipPct: Float,
    val shadowCrushPct: Float,
    val estimatedDynamicRangeEv: Float,
) {
    val summaryLabel: String
        get() = "Clip R/G/B: %.1f%%/%.1f%%/%.1f%% • Shadows: %.1f%% • DR: ~%.1f EV".format(
            redClipPct, greenClipPct, blueClipPct, shadowCrushPct, estimatedDynamicRangeEv,
        )

    companion object {
        fun analyze(source: Bitmap): ExifClippingStats? {
            if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
            var swBmp: Bitmap? = null
            return try {
                val target = if (source.config == Bitmap.Config.HARDWARE) {
                    source.copy(Bitmap.Config.ARGB_8888, false)?.also { swBmp = it } ?: return null
                } else source
                val w = target.width
                val h = target.height
                val rowPx = IntArray(w)
                val yStep = (h / 120).coerceAtLeast(1)
                val xStep = (w / 200).coerceAtLeast(1)

                var rClip = 0; var gClip = 0; var bClip = 0; var sCrush = 0
                var minLuma = 1f; var maxLuma = 0f; var count = 0

                var y = 0
                while (y < h) {
                    target.getPixels(rowPx, 0, w, 0, y, w, 1)
                    var x = 0
                    while (x < w) {
                        val c = rowPx[x]
                        val r = Color.red(c)
                        val g = Color.green(c)
                        val b = Color.blue(c)
                        if (r >= 253) rClip++
                        if (g >= 253) gClip++
                        if (b >= 253) bClip++
                        val luma = (r * 0.2126f + g * 0.7152f + b * 0.0722f) / 255f
                        if (luma <= 0.015f) sCrush++
                        if (luma > 0.002f && luma < minLuma) minLuma = luma
                        if (luma > maxLuma) maxLuma = luma
                        count++
                        x += xStep
                    }
                    y += yStep
                }
                if (count == 0) return null
                val denom = count.toFloat()
                val dr = log2((maxLuma / minLuma.coerceAtLeast(0.002f)).coerceAtLeast(1f)).coerceIn(0f, 16f)
                ExifClippingStats(
                    redClipPct = rClip * 100f / denom,
                    greenClipPct = gClip * 100f / denom,
                    blueClipPct = bClip * 100f / denom,
                    shadowCrushPct = sCrush * 100f / denom,
                    estimatedDynamicRangeEv = dr,
                )
            } catch (_: Throwable) {
                null
            } finally {
                swBmp?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }
}
