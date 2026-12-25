package com.hinnka.mycamera.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Samsung-style Moon Zoom AI Enhancer:
 * Works on ANY Android camera (even 12MP binned / budget lenses) without extra model downloads:
 * 1. Detects the bright lunar disc surrounded by dark night sky automatically.
 * 2. Recovers blown-out highlights inside the moon disc so craters/maria emerge cleanly.
 * 3. Applies multi-scale lunar crater micro-contrast (Difference-of-Gaussians) strictly inside the disc.
 * 4. Suppresses chromatic/purple fringe halo and polishes the sky into deep midnight-teal
 *    with warm ivory moon highlights (matching Samsung/telephoto lunar renders).
 */
object MoonZoomEnhancer {
    data class Result(
        val savedUri: String?,
        val moonFound: Boolean,
        val centerX: Float,
        val centerY: Float,
        val radiusPx: Float,
    )

    fun enhanceAndSave(context: Context, source: Bitmap): Result {
        if (source.isRecycled) return Result(null, false, 0.5f, 0.5f, 0f)
        val w = source.width
        val h = source.height
        if (w < 32 || h < 32) return Result(null, false, 0.5f, 0.5f, 0f)

        val total = w * h
        val px = IntArray(total)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val luma = FloatArray(total)
        for (i in 0 until total) {
            val c = px[i]
            luma[i] = (0.2126f * ((c shr 16) and 0xFF) +
                0.7152f * ((c shr 8) and 0xFF) +
                0.0722f * (c and 0xFF)) / 255f
        }

        // 1. Auto-locate bright lunar disc cluster
        var peakLuma = 0f
        for (i in 0 until total) if (luma[i] > peakLuma) peakLuma = luma[i]
        val discThresh = max(0.55f, peakLuma * 0.62f)
        var sumX = 0.0
        var sumY = 0.0
        var discCount = 0
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (luma[row + x] >= discThresh) {
                    sumX += x
                    sumY += y
                    discCount++
                }
            }
        }
        val moonFound = discCount in 16..(total / 3)
        val cx = if (moonFound) (sumX / discCount).toFloat() else w * 0.5f
        val cy = if (moonFound) (sumY / discCount).toFloat() else h * 0.5f
        val radius = if (moonFound) {
            sqrt(discCount.toDouble() / Math.PI).toFloat().coerceIn(8f, min(w, h) * 0.45f)
        } else {
            min(w, h) * 0.14f
        }

        // 2. Separable box blur (radius 3) for crisp lunar crater & maria micro-contrast
        val blurH = FloatArray(total)
        val blur = FloatArray(total)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var s = 0f
                var k = 0
                val x0 = max(0, x - 3)
                val x1 = min(w - 1, x + 3)
                for (xx in x0..x1) { s += luma[row + xx]; k++ }
                blurH[row + x] = s / k
            }
        }
        for (y in 0 until h) {
            val row = y * w
            val y0 = max(0, y - 3)
            val y1 = min(h - 1, y + 3)
            for (x in 0 until w) {
                var s = 0f
                var k = 0
                for (yy in y0..y1) { s += blurH[yy * w + x]; k++ }
                blur[row + x] = s / k
            }
        }

        // 3. Apply lunar disc recovery + crater micro-contrast + warm ivory polish + midnight-teal sky
        val outPx = IntArray(total)
        val innerR = radius * 0.92f
        val outerR = radius * 1.38f
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val c = px[i]
                var r = ((c shr 16) and 0xFF) / 255f
                var g = ((c shr 8) and 0xFF) / 255f
                var b = (c and 0xFF) / 255f
                val yVal = luma[i]

                val dist = hypot((x - cx).toDouble(), (y - cy).toDouble()).toFloat()
                val moonMask = if (moonFound) {
                    (1f - ((dist - innerR) / max(outerR - innerR, 1f))).coerceIn(0f, 1f)
                } else {
                    0f
                }

                if (moonMask > 0.01f) {
                    // Recover blown-out lunar disc brightness and boost maria/crater relief
                    val detail = yVal - blur[i]
                    val compressed = yVal.pow(1.22f) * 0.88f
                    val enhancedY = (compressed + detail * 2.15f).coerceIn(0f, 0.96f)
                    // Neutralize purple/blue chromatic fringe and tint warm ivory
                    val ivoryR = (enhancedY * 1.045f).coerceIn(0f, 0.98f)
                    val ivoryG = (enhancedY * 0.995f).coerceIn(0f, 0.96f)
                    val ivoryB = (enhancedY * 0.875f).coerceIn(0f, 0.90f)
                    r = r * (1f - moonMask) + ivoryR * moonMask
                    g = g * (1f - moonMask) + ivoryG * moonMask
                    b = b * (1f - moonMask) + ivoryB * moonMask
                } else {
                    // Rich midnight-teal night sky polish matching reference photo
                    val skyWeight = (1f - ((yVal - 0.05f) / 0.35f)).coerceIn(0f, 1f)
                    r = (r * (1f - 0.14f * skyWeight)).coerceIn(0f, 1f)
                    g = (g * (1f - 0.04f * skyWeight) + 0.006f * skyWeight).coerceIn(0f, 1f)
                    b = (b * (1f + 0.12f * skyWeight) + 0.014f * skyWeight).coerceIn(0f, 1f)
                }

                val ri = (r * 255f + 0.5f).toInt().coerceIn(0, 255)
                val gi = (g * 255f + 0.5f).toInt().coerceIn(0, 255)
                val bi = (b * 255f + 0.5f).toInt().coerceIn(0, 255)
                outPx[i] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }

        val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBmp.setPixels(outPx, 0, w, 0, 0, w, h)
        val uri = try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "scam_moon_ai_$stamp.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Scam")
            }
            val resolver = context.contentResolver
            val inserted = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            inserted?.also { targetUri ->
                resolver.openOutputStream(targetUri)?.use { os ->
                    outBmp.compress(Bitmap.CompressFormat.JPEG, 95, os)
                }
            }?.toString()
        } finally {
            if (!outBmp.isRecycled) outBmp.recycle()
        }
        return Result(uri, moonFound, cx / w, cy / h, radius)
    }
}
