package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Zero-download, universal offline Batch 3 studio processors:
 * 1. Moving-Water Long-Exposure Silky Blend (6-frame linear average)
 * 2. Traffic Light-Trail Accumulator (8-frame max-bright composite)
 * 3. Atmospheric Haze / Dehaze Filter (dark-channel-inspired airlight cut)
 * 4. Landscape Sky & Foliage Separation Enhancer
 * 5. Product / Commercial Clean Studio Backdrop Polish
 * 6. Hyperfocal Distance & Focus-Bracket Step Calculator
 * 7. Offline Camera Diagnostics & Handheld Quality Card
 */
object Batch3LabProcessors {

    private fun saveJpeg(context: Context, bmp: Bitmap, prefix: String): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_$stamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val wrote = resolver.openOutputStream(uri)?.use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
            } == true
            if (!wrote) {
                resolver.delete(uri, null, null)
                null
            } else {
                uri.toString()
            }
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private inline fun transformAndSave(
        context: Context,
        source: Bitmap,
        prefix: String,
        transform: (px: IntArray, w: Int, h: Int) -> IntArray,
    ): String? {
        if (source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val outPx = transform(px, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return try {
            saveJpeg(context, out, prefix)
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    private fun pack(r: Float, g: Float, b: Float): Int {
        val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun luma(c: Int): Float =
        0.2126f * (((c shr 16) and 0xFF) / 255f) +
            0.7152f * (((c shr 8) and 0xFF) / 255f) +
            0.0722f * ((c and 0xFF) / 255f)

    /** #1 Moving-Water Long-Exposure Silky Blend (averages sequential frames cleanly). */
    fun buildSilkyWaterBlend(context: Context, frames: List<Bitmap>): String? {
        val valid = frames.filter { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (valid.isEmpty()) return null
        val w = valid[0].width
        val h = valid[0].height
        val sumR = IntArray(w * h)
        val sumG = IntArray(w * h)
        val sumB = IntArray(w * h)
        val tmp = IntArray(w * h)
        for (f in valid) {
            val src = if (f.width != w || f.height != h) Bitmap.createScaledBitmap(f, w, h, true) else f
            src.getPixels(tmp, 0, w, 0, 0, w, h)
            if (src !== f && !src.isRecycled) src.recycle()
            for (i in tmp.indices) {
                val c = tmp[i]
                sumR[i] += (c shr 16) and 0xFF
                sumG[i] += (c shr 8) and 0xFF
                sumB[i] += c and 0xFF
            }
        }
        val n = valid.size
        val outPx = IntArray(w * h) { i ->
            (0xFF shl 24) or
                ((sumR[i] / n) shl 16) or
                ((sumG[i] / n) shl 8) or
                (sumB[i] / n)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return try {
            saveJpeg(context, out, "scam_silky_water")
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    /** #2 Traffic Light-Trail Accumulator (brightest pixel max-stack preserving sharp city scene). */
    fun buildTrafficLightTrails(context: Context, frames: List<Bitmap>): String? {
        val valid = frames.filter { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (valid.isEmpty()) return null
        val w = valid[0].width
        val h = valid[0].height
        val accum = IntArray(w * h)
        val tmp = IntArray(w * h)
        valid[0].getPixels(accum, 0, w, 0, 0, w, h)
        for (idx in 1 until valid.size) {
            val f = valid[idx]
            val src = if (f.width != w || f.height != h) Bitmap.createScaledBitmap(f, w, h, true) else f
            src.getPixels(tmp, 0, w, 0, 0, w, h)
            if (src !== f && !src.isRecycled) src.recycle()
            for (i in accum.indices) {
                val a = accum[i]; val b = tmp[i]
                if (luma(b) > luma(a)) accum[i] = b
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(accum, 0, w, 0, 0, w, h)
        return try {
            saveJpeg(context, out, "scam_traffic_trails")
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    /** #3 Atmospheric Haze / Dehaze Filter (dark-channel-inspired airlight subtraction). */
    fun applyDehaze(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_dehaze") { px, _, _ ->
            var airR = 0.9f; var airG = 0.92f; var airB = 0.96f
            var maxAirLuma = 0f
            val step = max(1, px.size / 1024)
            val darkSamples = FloatArray((px.size / step) + 2)
            var sCount = 0
            var idx = 0
            while (idx < px.size) {
                val c = px[idx]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val dc = min(r, min(g, b))
                if (sCount < darkSamples.size) darkSamples[sCount++] = dc
                val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (l > maxAirLuma && l < 0.98f) {
                    maxAirLuma = l
                    airR = r; airG = g; airB = b
                }
                idx += step
            }
            val p2Dark = if (sCount > 0) {
                darkSamples.sort(0, sCount)
                darkSamples[(sCount * 0.02f).toInt().coerceIn(0, sCount - 1)]
            } else 0f
            val hazeAmt = (p2Dark * 0.72f).coerceIn(0f, 0.28f)
            val t = (1f - hazeAmt).coerceIn(0.68f, 1f)
            IntArray(px.size) { i ->
                val c = px[i]
                val r = (((c shr 16) and 0xFF) / 255f - airR * hazeAmt) / t
                val g = (((c shr 8) and 0xFF) / 255f - airG * hazeAmt) / t
                val b = ((c and 0xFF) / 255f - airB * hazeAmt) / t
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                pack(
                    lum + (r - lum) * 1.12f,
                    lum + (g - lum) * 1.12f,
                    lum + (b - lum) * 1.12f,
                )
            }
        }

    /** #4 Landscape Sky & Foliage Separation Enhancer (deeper sky blues + natural greens). */
    fun applyLandscapeSeparation(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_landscape_sep") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val skyWeight = (1f - (y.toFloat() / (h * 0.58f))).coerceIn(0f, 1f)
                val row = y * w
                for (x in 0 until w) {
                    val c = px[row + x]
                    var r = ((c shr 16) and 0xFF) / 255f
                    var g = ((c shr 8) and 0xFF) / 255f
                    var b = (c and 0xFF) / 255f
                    // Deepen washed-out blue skies gently
                    if (b > r && b > g * 0.96f && skyWeight > 0f) {
                        r *= (1f - 0.10f * skyWeight)
                        g *= (1f - 0.04f * skyWeight)
                        b = (b * (1f + 0.07f * skyWeight)).coerceAtMost(1f)
                    } else if (g > r * 1.02f && g > b * 1.05f) {
                        // Natural restrained foliage green (avoids neon greens)
                        r *= 0.98f
                        g = (g * 1.06f).coerceAtMost(1f)
                        b *= 0.94f
                    }
                    out[row + x] = pack(r, g, b)
                }
            }
            out
        }

    /** #5 Product / Commercial Clean Studio Backdrop Polish (neutral background + crisp edges). */
    fun applyProductStudioPolish(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_product_studio") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val ym = max(0, y - 1) * w; val row = y * w; val yp = min(h - 1, y + 1) * w
                for (x in 0 until w) {
                    val xm = max(0, x - 1); val xp = min(w - 1, x + 1)
                    val c = px[row + x]
                    var r = ((c shr 16) and 0xFF) / 255f
                    var g = ((c shr 8) and 0xFF) / 255f
                    var b = (c and 0xFF) / 255f
                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val sat = max(r, max(g, b)) - min(r, min(g, b))
                    // Neutralize color cast on bright low-saturation studio backdrops
                    if (lum > 0.62f && sat < 0.16f) {
                        r += (lum - r) * 0.65f
                        g += (lum - g) * 0.65f
                        b += (lum - b) * 0.65f
                        val lift = 0.04f
                        r += lift; g += lift; b += lift
                    } else {
                        val avg = (luma(px[ym + x]) + luma(px[yp + x]) + luma(px[row + xm]) + luma(px[row + xp])) * 0.25f
                        val pop = (lum - avg) * 0.50f
                        r += pop; g += pop; b += pop
                    }
                    out[row + x] = pack(r, g, b)
                }
            }
            out
        }

    /** #6 Hyperfocal Distance & Focus-Bracket Step Calculator (universal full-frame equiv formula). */
    fun calculateHyperfocalAndBracket(focalMmEq: Float, apertureF: Float = 1.8f): String {
        // Approximate 35mm-equiv circle of confusion = 0.030mm
        val f = focalMmEq.coerceIn(12f, 200f)
        val n = apertureF.coerceIn(1.2f, 16f)
        val cocMm = 0.030f
        val hyperM = ((f * f) / (n * cocMm) + f) / 1000f
        val bracketSteps = when {
            f >= 85f -> 9
            f >= 50f -> 7
            f >= 35f -> 5
            else -> 4
        }
        return String.format(
            Locale.US,
            "%.0fmm f/%.1f → Hyperfocal %.1fm • Macro bracket: %d steps",
            f, n, hyperM, bracketSteps,
        )
    }

    /** #7 Offline Camera Diagnostics & Handheld Quality Card. */
    fun buildCameraDiagnostics(
        modeName: String,
        engineName: String,
        zoomRatio: Float,
        isRawSupported: Boolean,
        evSteps: Int,
    ): String {
        val recShutter = max(1, (zoomRatio * 30f).toInt())
        val rawTag = if (isRawSupported) "RAW OK" else "JPEG mode"
        return "$modeName • $engineName • $rawTag • Min handheld ~1/${recShutter}s • EV $evSteps"
    }
}
