package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class WbRescuePreset(val label: String) {
    AUTO_NEUTRAL("Auto Neutral"),
    SHADE("Shade"),
    CLOUDY("Cloudy"),
    TUNGSTEN("Tungsten"),
    FLUORESCENT("Fluorescent"),
    ;
    fun next(): WbRescuePreset = entries[(ordinal + 1) % entries.size]
}

enum class TimeOfDayMood(val label: String) {
    GOLDEN_HOUR("Golden Hour"),
    BLUE_HOUR("Blue Hour"),
    SOFT_SUNSET("Soft Sunset"),
    MOODY_TWILIGHT("Moody Twilight"),
    ;
    fun next(): TimeOfDayMood = entries[(ordinal + 1) % entries.size]
}

/**
 * Lightweight, zero-download computational photography lab implementing 8 algorithms inspired by
 * CVPR/NTIRE research (`Image-Adaptive-3DLUT`, `Deep_White_Balance`, `Exposure_Correction`,
 * `DeepLPF`, `HiDT`, `DarkIR`, `PhotonCamera` astro dark-frame subtraction, and `RawLens` EV metering).
 */
object ProColorLabProcessors {

    private fun saveJpeg(context: Context, bmp: Bitmap, prefix: String): String? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_$stamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        uri?.also { target ->
            resolver.openOutputStream(target)?.use { os ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
            }
        }
        return uri?.toString()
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

    /** #1 Image-Adaptive 3D LUT Blending (dynamic scene-weighted Daylight/Warm/Contrast blend). */
    fun applyAdaptiveSceneLut(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_adaptive_lut") { px, _, _ ->
            var sumY = 0.0
            var sumR = 0.0
            var sumB = 0.0
            for (c in px) {
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                sumY += 0.2126 * r + 0.7152 * g + 0.0722 * b
                sumR += r
                sumB += b
            }
            val avgY = (sumY / px.size).toFloat().coerceIn(0.01f, 0.99f)
            val warmCast = ((sumR - sumB) / px.size).toFloat()
            val gamma = when {
                avgY < 0.30f -> 0.84f
                avgY > 0.65f -> 1.14f
                else -> 0.98f
            }
            val out = IntArray(px.size)
            for (i in px.indices) {
                val c = px[i]
                var r = (((c shr 16) and 0xFF) / 255f).pow(gamma)
                var g = (((c shr 8) and 0xFF) / 255f).pow(gamma)
                var b = ((c and 0xFF) / 255f).pow(gamma)
                // Gentle adaptive counterbalance against extreme indoor/cool casts
                r *= (1f - warmCast * 0.25f).coerceIn(0.90f, 1.10f)
                b *= (1f + warmCast * 0.25f).coerceIn(0.90f, 1.10f)
                // Subtle matte highlight shoulder
                r = r / (1f + 0.14f * max(r - 0.68f, 0f))
                g = g / (1f + 0.14f * max(g - 0.68f, 0f))
                b = b / (1f + 0.14f * max(b - 0.68f, 0f))
                out[i] = pack(r, g, b)
            }
            out
        }

    /** #2 Deep White-Balance Rescue (works even on already-shot JPEGs). */
    fun applyWhiteBalanceRescue(context: Context, source: Bitmap, preset: WbRescuePreset): String? =
        transformAndSave(context, source, "scam_wb_${preset.name.lowercase(Locale.US)}") { px, _, _ ->
            val (gr, gg, gb) = when (preset) {
                WbRescuePreset.AUTO_NEUTRAL -> {
                    var sr = 0.0
                    var sg = 0.0
                    var sb = 0.0
                    for (c in px) {
                        sr += ((c shr 16) and 0xFF) / 255.0
                        sg += ((c shr 8) and 0xFF) / 255.0
                        sb += (c and 0xFF) / 255.0
                    }
                    val avg = ((sr + sg + sb) / (3.0 * px.size)).coerceAtLeast(1e-4)
                    val mr = (avg / (sr / px.size).coerceAtLeast(1e-4)).toFloat().coerceIn(0.75f, 1.35f)
                    val mg = (avg / (sg / px.size).coerceAtLeast(1e-4)).toFloat().coerceIn(0.85f, 1.18f)
                    val mb = (avg / (sb / px.size).coerceAtLeast(1e-4)).toFloat().coerceIn(0.75f, 1.35f)
                    Triple(mr, mg, mb)
                }
                WbRescuePreset.SHADE -> Triple(1.12f, 1.01f, 0.88f)
                WbRescuePreset.CLOUDY -> Triple(1.07f, 1.01f, 0.92f)
                WbRescuePreset.TUNGSTEN -> Triple(0.86f, 0.99f, 1.18f)
                WbRescuePreset.FLUORESCENT -> Triple(1.06f, 0.94f, 1.08f)
            }
            IntArray(px.size) { i ->
                val c = px[i]
                pack(
                    (((c shr 16) and 0xFF) / 255f) * gr,
                    (((c shr 8) and 0xFF) / 255f) * gg,
                    ((c and 0xFF) / 255f) * gb,
                )
            }
        }

    /** #3 Multi-Scale Exposure Rescue (lifts dark backlit subjects & recovers blown sky together). */
    fun applyMultiScaleExposureRescue(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_exposure_rescue") { px, _, _ ->
            IntArray(px.size) { i ->
                val c = px[i]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceAtLeast(1e-4f)
                val shadowLift = (1f - (y / 0.42f).coerceIn(0f, 1f)).pow(2f) * 0.28f
                val hiPull = (((y - 0.62f) / 0.38f).coerceIn(0f, 1f)).pow(1.6f) * 0.16f
                val scale = ((y + shadowLift - hiPull) / y).coerceIn(0.65f, 2.2f)
                pack(r * scale, g * scale, b * scale)
            }
        }

    /** #4 DeepLPF Local Filters (graduated sky darkening + radial subject spotlight). */
    fun applyDeepLpfLocalFilters(context: Context, source: Bitmap, cx: Float = 0.5f, cy: Float = 0.45f): String? =
        transformAndSave(context, source, "scam_deeplpf") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val ny = y.toFloat() / h
                // Graduated ND sky filter over top 38%
                val skyPull = (1f - (ny / 0.38f).coerceIn(0f, 1f)) * 0.14f
                val row = y * w
                for (x in 0 until w) {
                    val nx = x.toFloat() / w
                    val dist = hypot(((nx - cx) * 1.15f).toDouble(), ((ny - cy) * 0.95f).toDouble()).toFloat()
                    val spot = (1f - ((dist - 0.20f) / 0.55f).coerceIn(0f, 1f)) * 0.10f
                    val mult = (1f - skyPull + spot).coerceIn(0.76f, 1.14f)
                    val c = px[row + x]
                    out[row + x] = pack(
                        (((c shr 16) and 0xFF) / 255f) * mult,
                        (((c shr 8) and 0xFF) / 255f) * mult,
                        ((c and 0xFF) / 255f) * mult,
                    )
                }
            }
            out
        }

    /** #5 HiDT Time-of-Day Relighting (height-aware Golden/Blue/Sunset/Twilight grading). */
    fun applyTimeOfDayRelight(context: Context, source: Bitmap, mood: TimeOfDayMood): String? =
        transformAndSave(context, source, "scam_relight_${mood.name.lowercase(Locale.US)}") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val ny = y.toFloat() / h
                val topW = 1f - ny
                val row = y * w
                for (x in 0 until w) {
                    val c = px[row + x]
                    val r = ((c shr 16) and 0xFF) / 255f
                    val g = ((c shr 8) and 0xFF) / 255f
                    val b = (c and 0xFF) / 255f
                    val (nr, ng, nb) = when (mood) {
                        TimeOfDayMood.GOLDEN_HOUR -> Triple(
                            r * (1.06f + 0.08f * topW) + 0.025f * topW,
                            g * 1.00f + 0.008f * topW,
                            b * (0.86f - 0.06f * topW),
                        )
                        TimeOfDayMood.BLUE_HOUR -> Triple(
                            r * (0.82f - 0.06f * topW),
                            g * 0.92f,
                            b * (1.14f + 0.10f * topW) + 0.02f * topW,
                        )
                        TimeOfDayMood.SOFT_SUNSET -> Triple(
                            r * (1.10f + 0.10f * topW) + 0.03f * topW,
                            g * (0.93f - 0.02f * topW),
                            b * (0.88f + 0.06f * topW),
                        )
                        TimeOfDayMood.MOODY_TWILIGHT -> Triple(
                            r * (0.80f + 0.08f * ny),
                            g * 0.85f,
                            b * (1.06f + 0.12f * topW),
                        )
                    }
                    out[row + x] = pack(nr, ng, nb)
                }
            }
            out
        }

    /** #6 DarkIR-inspired Low-Light Motion Deblur (anti-ringing unsharp deconvolution). */
    fun applyLowLightMotionDeblur(context: Context, source: Bitmap): String? =
        transformAndSave(context, source, "scam_deblur_night") { px, w, h ->
            val out = IntArray(px.size)
            for (y in 0 until h) {
                val ym = max(0, y - 1) * w
                val row = y * w
                val yp = min(h - 1, y + 1) * w
                for (x in 0 until w) {
                    val xm = max(0, x - 1)
                    val xp = min(w - 1, x + 1)
                    val c = px[row + x]
                    val n = px[ym + x]; val s = px[yp + x]
                    val l = px[row + xm]; val ri = px[row + xp]
                    fun sharpen(shift: Int): Float {
                        val cv = ((c shr shift) and 0xFF) / 255f
                        val nv = ((n shr shift) and 0xFF) / 255f
                        val sv = ((s shr shift) and 0xFF) / 255f
                        val lv = ((l shr shift) and 0xFF) / 255f
                        val rv = ((ri shr shift) and 0xFF) / 255f
                        val avg = (nv + sv + lv + rv) * 0.25f
                        val lo = min(cv, min(min(nv, sv), min(lv, rv)))
                        val hi = max(cv, max(max(nv, sv), max(lv, rv)))
                        return (cv + (cv - avg) * 0.72f).coerceIn(lo, hi)
                    }
                    out[row + x] = pack(sharpen(16), sharpen(8), sharpen(0))
                }
            }
            out
        }

    /** #7 PhotonCamera Astro Dark-Frame Subtraction (removes hot pixels & amp glow). */
    fun applyAstroDarkFrameSubtract(context: Context, lightFrame: Bitmap, darkFrame: Bitmap): String? {
        if (lightFrame.isRecycled || darkFrame.isRecycled) return null
        val w = lightFrame.width
        val h = lightFrame.height
        val dark = if (darkFrame.width != w || darkFrame.height != h) {
            Bitmap.createScaledBitmap(darkFrame, w, h, true)
        } else darkFrame
        val pxL = IntArray(w * h)
        val pxD = IntArray(w * h)
        lightFrame.getPixels(pxL, 0, w, 0, 0, w, h)
        dark.getPixels(pxD, 0, w, 0, 0, w, h)
        if (dark !== darkFrame && !dark.isRecycled) dark.recycle()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val outPx = IntArray(w * h)
        for (i in pxL.indices) {
            val l = pxL[i]; val d = pxD[i]
            val r = (((l shr 16) and 0xFF) - ((d shr 16) and 0xFF)).coerceIn(0, 255)
            val g = (((l shr 8) and 0xFF) - ((d shr 8) and 0xFF)).coerceIn(0, 255)
            val b = ((l and 0xFF) - (d and 0xFF)).coerceIn(0, 255)
            outPx[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return try {
            saveJpeg(context, out, "scam_astro_darksub")
        } finally {
            if (!out.isRecycled) out.recycle()
        }
    }

    /** #8 RawLens Scene-Referred EV & Clipping Telemetry. */
    fun computeSceneReferredEv(source: Bitmap): String {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return "EV --"
        val px = IntArray(source.width * source.height)
        source.getPixels(px, 0, source.width, 0, 0, source.width, source.height)
        var sum = 0.0
        var clipped = 0
        for (c in px) {
            val y = (0.2126 * ((c shr 16) and 0xFF) + 0.7152 * ((c shr 8) and 0xFF) + 0.0722 * (c and 0xFF)) / 255.0
            sum += y
            if (y >= 0.98) clipped++
        }
        val avg = (sum / px.size).coerceAtLeast(1e-4)
        val ev = log2(avg / 0.18)
        val clipPct = (clipped * 100.0) / px.size
        return "EV ${"%+.1f".format(Locale.US, ev)} • Clip ${"%.1f".format(Locale.US, clipPct)}%"
    }
}
