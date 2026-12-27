package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Software multi-zone white balance for mixed-lighting scenes (e.g., cool shadows + warm
 * tungsten highlights). Applies independent shadow and highlight WB multipliers with smooth
 * luma-weighted blending so transitions never band.
 */
object MultiZoneWhiteBalance {

    data class Gains(
        val shadowR: Float = 1.0f,
        val shadowG: Float = 1.0f,
        val shadowB: Float = 1.0f,
        val highlightR: Float = 1.0f,
        val highlightG: Float = 1.0f,
        val highlightB: Float = 1.0f,
    )

    /**
     * Estimates separate shadow (luma < 0.35) and highlight (luma > 0.65) gray-world gains.
     */
    fun estimateMixedLightingGains(source: Bitmap, maxCorrection: Float = 0.25f): Gains {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val step = ((w * h) / 16_000).coerceAtLeast(1)

        var sR = 0.0; var sG = 0.0; var sB = 0.0; var sN = 0
        var hR = 0.0; var hG = 0.0; var hB = 0.0; var hN = 0

        var i = 0
        while (i < px.size) {
            val c = px[i]
            val r = Color.red(c) / 255.0
            val g = Color.green(c) / 255.0
            val b = Color.blue(c) / 255.0
            val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
            when {
                y in 0.06..0.35 -> { sR += r; sG += g; sB += b; sN++ }
                y in 0.65..0.95 -> { hR += r; hG += g; hB += b; hN++ }
            }
            i += step
        }

        val lo = (1f - maxCorrection).coerceIn(0.5f, 1f)
        val hi = (1f + maxCorrection).coerceIn(1f, 1.5f)
        fun zoneGain(sumR: Double, sumG: Double, sumB: Double, n: Int): Triple<Float, Float, Float> {
            if (n < 32) return Triple(1f, 1f, 1f)
            val avgR = sumR / n
            val avgG = sumG / n
            val avgB = sumB / n
            val gray = (avgR + avgG + avgB) / 3.0
            if (gray < 0.01) return Triple(1f, 1f, 1f)
            return Triple(
                (gray / avgR.coerceAtLeast(0.01)).toFloat().coerceIn(lo, hi),
                (gray / avgG.coerceAtLeast(0.01)).toFloat().coerceIn(lo, hi),
                (gray / avgB.coerceAtLeast(0.01)).toFloat().coerceIn(lo, hi),
            )
        }

        val (sr, sg, sb) = zoneGain(sR, sG, sB, sN)
        val (hr, hg, hb) = zoneGain(hR, hG, hB, hN)
        return Gains(sr, sg, sb, hr, hg, hb)
    }

    fun apply(source: Bitmap, gains: Gains = estimateMixedLightingGains(source), strength: Float = 0.7f): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(px.size)
        val s = strength.coerceIn(0f, 1f)

        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c) / 255f
            val g = Color.green(c) / 255f
            val b = Color.blue(c) / 255f
            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
            val t = ((y - 0.25f) / 0.50f).coerceIn(0f, 1f)
            val gr = (1f - s) + s * (gains.shadowR * (1f - t) + gains.highlightR * t)
            val gg = (1f - s) + s * (gains.shadowG * (1f - t) + gains.highlightG * t)
            val gb = (1f - s) + s * (gains.shadowB * (1f - t) + gains.highlightB * t)
            out[i] = Color.argb(
                Color.alpha(c),
                (r * gr * 255f + 0.5f).toInt().coerceIn(0, 255),
                (g * gg * 255f + 0.5f).toInt().coerceIn(0, 255),
                (b * gb * 255f + 0.5f).toInt().coerceIn(0, 255),
            )
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
