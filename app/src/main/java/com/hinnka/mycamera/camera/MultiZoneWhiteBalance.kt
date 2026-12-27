package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.pow

/**
 * Software multi-zone white balance for mixed-lighting scenes (e.g., cool shadows + warm
 * tungsten highlights). Samples via row-strided buffer (low RAM) and anchors gains to green
 * in linear light so luminance stays consistent across shadow/highlight zones.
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

    fun estimateMixedLightingGains(source: Bitmap, maxCorrection: Float = 0.25f): Gains {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return Gains()
        val w = source.width
        val h = source.height
        val rowPx = IntArray(w)
        val yStep = (h / 96).coerceAtLeast(1)
        val xStep = (w / 160).coerceAtLeast(1)

        var sR = 0.0; var sG = 0.0; var sB = 0.0; var sN = 0
        var hR = 0.0; var hG = 0.0; var hB = 0.0; var hN = 0

        var y = 0
        while (y < h) {
            source.getPixels(rowPx, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                val c = rowPx[x]
                val r = (Color.red(c) / 255.0).pow(2.2)
                val g = (Color.green(c) / 255.0).pow(2.2)
                val b = (Color.blue(c) / 255.0).pow(2.2)
                val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
                when {
                    luma in 0.01..0.16 -> { sR += r; sG += g; sB += b; sN++ }
                    luma in 0.40..0.90 -> { hR += r; hG += g; hB += b; hN++ }
                }
                x += xStep
            }
            y += yStep
        }

        val lo = (1f - maxCorrection).coerceIn(0.5f, 1f)
        val hi = (1f + maxCorrection).coerceIn(1f, 1.5f)
        fun zoneGain(sumR: Double, sumG: Double, sumB: Double, n: Int): Triple<Float, Float, Float> {
            if (n < 32) return Triple(1f, 1f, 1f)
            val avgR = sumR / n
            val avgG = sumG / n
            val avgB = sumB / n
            if (avgG < 0.005) return Triple(1f, 1f, 1f)
            return Triple(
                (avgG / avgR.coerceAtLeast(0.005)).toFloat().coerceIn(lo, hi),
                1f,
                (avgG / avgB.coerceAtLeast(0.005)).toFloat().coerceIn(lo, hi),
            )
        }

        val (sr, sg, sb) = zoneGain(sR, sG, sB, sN)
        val (hr, hg, hb) = zoneGain(hR, hG, hB, hN)
        return Gains(sr, sg, sb, hr, hg, hb)
    }

    fun apply(source: Bitmap, gains: Gains = estimateMixedLightingGains(source), strength: Float = 0.7f): Bitmap {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return source
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(px.size)
        val s = strength.coerceIn(0f, 1f)

        for (i in px.indices) {
            val c = px[i]
            val r = (Color.red(c) / 255f).coerceAtLeast(1e-6f).pow(2.2f)
            val g = (Color.green(c) / 255f).coerceAtLeast(1e-6f).pow(2.2f)
            val b = (Color.blue(c) / 255f).coerceAtLeast(1e-6f).pow(2.2f)
            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
            val t = ((y - 0.12f) / 0.40f).coerceIn(0f, 1f)
            val gr = (1f - s) + s * (gains.shadowR * (1f - t) + gains.highlightR * t)
            val gg = (1f - s) + s * (gains.shadowG * (1f - t) + gains.highlightG * t)
            val gb = (1f - s) + s * (gains.shadowB * (1f - t) + gains.highlightB * t)
            val ro = (r * gr).coerceIn(1e-6f, 1f).pow(1f / 2.2f)
            val go = (g * gg).coerceIn(1e-6f, 1f).pow(1f / 2.2f)
            val bo = (b * gb).coerceIn(1e-6f, 1f).pow(1f / 2.2f)
            out[i] = Color.argb(
                Color.alpha(c),
                (ro * 255f + 0.5f).toInt().coerceIn(0, 255),
                (go * 255f + 0.5f).toInt().coerceIn(0, 255),
                (bo * 255f + 0.5f).toInt().coerceIn(0, 255),
            )
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
