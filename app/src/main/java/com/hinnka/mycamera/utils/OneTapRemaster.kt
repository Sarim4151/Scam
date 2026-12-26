package com.hinnka.mycamera.utils

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Samsung S25 Ultra-style "One-Tap Remaster" for any saved Gallery photo.
 * Zero-download, pure Kotlin: 2nd-98th percentile contrast stretch, gentle shadow lift,
 * natural vibrance boost, and halo-free edge-aware sharpening. Dynamically bounded for safety.
 */
object OneTapRemaster {

    fun remaster(source: Bitmap): Bitmap? {
        if (source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w < 8 || h < 8) return null
        val total = w * h
        // Keep allocation safe on low-heap devices
        val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
        val freeHeap = (maxHeap - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
            .coerceAtLeast(32L * 1024L * 1024L)
        if (total.toLong() * 12L > freeHeap) return null

        val px = IntArray(total)
        source.getPixels(px, 0, w, 0, 0, w, h)

        // Build luma histogram for robust 2nd..98th percentile auto levels
        val hist = IntArray(256)
        val step = max(1, total / 250_000)
        var sampled = 0
        var i = 0
        while (i < total) {
            val c = px[i]
            val l = (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF))
                .toInt().coerceIn(0, 255)
            hist[l]++
            sampled++
            i += step
        }
        val lowTarget = (sampled * 0.02f).toInt()
        val highTarget = (sampled * 0.98f).toInt()
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowTarget) {
                pLow = v
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highTarget) {
                pHigh = v
                break
            }
        }
        val loF = (pLow / 255f).coerceIn(0f, 0.25f)
        val hiF = (pHigh / 255f).coerceIn(0.75f, 1f)
        val span = max(0.35f, hiF - loF)

        val toned = IntArray(total)
        for (idx in 0 until total) {
            val c = px[idx]
            var r = ((c shr 16) and 0xFF) / 255f
            var g = ((c shr 8) and 0xFF) / 255f
            var b = (c and 0xFF) / 255f

            // Gentle auto-levels blend (55% strength so photos never look harsh)
            val nr = ((r - loF) / span).coerceIn(0f, 1f)
            val ng = ((g - loF) / span).coerceIn(0f, 1f)
            val nb = ((b - loF) / span).coerceIn(0f, 1f)
            r = r * 0.45f + nr * 0.55f
            g = g * 0.45f + ng * 0.55f
            b = b * 0.45f + nb * 0.55f

            // Subtle shadow lift + natural S-curve highlight rolloff
            r = (r + 0.05f * r * (1f - r)).coerceIn(0f, 1f)
            g = (g + 0.05f * g * (1f - g)).coerceIn(0f, 1f)
            b = (b + 0.05f * b * (1f - b)).coerceIn(0f, 1f)

            // Gentle vibrance (boosts muted colors more than already-saturated skin/reds)
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = maxC - minC
            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val vib = 1f + 0.18f * (1f - sat)
            r = (lum + (r - lum) * vib).coerceIn(0f, 1f)
            g = (lum + (g - lum) * vib).coerceIn(0f, 1f)
            b = (lum + (b - lum) * vib).coerceIn(0f, 1f)

            val ri = (r * 255f + 0.5f).toInt().coerceIn(0, 255)
            val gi = (g * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bi = (b * 255f + 0.5f).toInt().coerceIn(0, 255)
            toned[idx] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
        }

        // Light edge-aware sharpening (halo-clamped)
        val out = toned.copyOf()
        for (y in 1 until h - 1) {
            val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
            for (x in 1 until w - 1) {
                val c = toned[row + x]
                val n = toned[ym + x]; val s = toned[yp + x]
                val l = toned[row + x - 1]; val ri = toned[row + x + 1]
                val edge = abs(((ri shr 8) and 0xFF) - ((l shr 8) and 0xFF)) +
                    abs(((s shr 8) and 0xFF) - ((n shr 8) and 0xFF))
                if (edge < 8) continue
                val gain = (edge / 90f).coerceIn(0f, 1f) * 0.42f
                fun sharp(shift: Int): Int {
                    val cv = (c shr shift) and 0xFF
                    val nv = (n shr shift) and 0xFF
                    val sv = (s shr shift) and 0xFF
                    val lv = (l shr shift) and 0xFF
                    val rv = (ri shr shift) and 0xFF
                    val avg = (nv + sv + lv + rv) * 0.25f
                    val lo = min(cv, min(min(nv, sv), min(lv, rv)))
                    val hi = max(cv, max(max(nv, sv), max(lv, rv)))
                    return (cv + (cv - avg) * gain).toInt().coerceIn(lo, hi)
                }
                out[row + x] = (0xFF shl 24) or (sharp(16) shl 16) or (sharp(8) shl 8) or sharp(0)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.setPixels(out, 0, w, 0, 0, w, h)
        }
    }
}
