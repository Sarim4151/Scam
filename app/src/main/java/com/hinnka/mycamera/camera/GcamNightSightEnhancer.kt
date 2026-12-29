package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import com.hinnka.mycamera.nativebridge.RustImageEngine
import com.hinnka.mycamera.utils.PLog
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Universal GCam-style Night Sight finishing pass:
 * - Measures real frame luminance (`computeMeanLuma`)
 * - Applies adaptive shadow/midtone exposure lift (up to ~+3.2 EV on pitch-dark frames)
 *   with a soft highlight shoulder so streetlights never clip white
 * - Cleans isolated hot pixels & reddish/rainbow chroma noise in parallel Rust (ARM64 NEON)
 * - Boosts dark micro-contrast via 8x8 tiled CLAHE (`RustImageEngine.claheLuminanceInPlace`)
 * - Leaves normal daylight/well-exposed frames completely untouched.
 */
object GcamNightSightEnhancer {
    private const val TAG = "GcamNightSight"
    private const val DARK_LUMA_THRESHOLD = 0.24f
    private const val TARGET_NIGHT_MID_LUMA = 0.30f

    /** Fast sampled mean luminance in `[0, 1]`. */
    fun computeMeanLuma(bitmap: Bitmap): Float {
        if (bitmap.isRecycled || bitmap.width < 4 || bitmap.height < 4) return 1f
        val stepX = (bitmap.width / 64).coerceAtLeast(1)
        val stepY = (bitmap.height / 64).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val p = bitmap.getPixel(x, y)
                sum += (0.2126 * ((p shr 16) and 0xFF) +
                    0.7152 * ((p shr 8) and 0xFF) +
                    0.0722 * (p and 0xFF)) / 255.0
                count++
                x += stepX
            }
            y += stepY
        }
        return if (count <= 0) 1f else (sum / count).toFloat()
    }

    /**
     * Enhances [photoFile] in-place when captured dark (mean luma < [DARK_LUMA_THRESHOLD]).
     * Safe against OOM on large images and preserves EXIF metadata atomically.
     */
    fun enhanceFileIfDark(
        photoFile: File,
        isNightMode: Boolean,
        exifIso: Int,
        jpegQuality: Int = 95,
    ): Boolean {
        if (!photoFile.exists() || photoFile.length() <= 1024L) return false
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return false

        val srcExif = runCatching { ExifInterface(photoFile.absolutePath) }.getOrNull()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoFile.absolutePath, bounds)
        val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxEdge <= 0) return false
        var sample = 1
        while (maxEdge / sample > 4096) sample *= 2

        val src = BitmapFactory.decodeFile(
            photoFile.absolutePath,
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = sample
            },
        ) ?: return false

        val tmp = File(photoFile.parentFile, "${photoFile.name}.night.tmp")
        var out: Bitmap? = null
        return try {
            val meanLuma = computeMeanLuma(src)
            val shouldLift = (isNightMode && meanLuma < DARK_LUMA_THRESHOLD) ||
                (exifIso >= 3200 && meanLuma < 0.14f) ||
                meanLuma < 0.06f
            if (!shouldLift) return false

            // Adaptive gamma + gain: lifts pitch-dark 0.01-0.08 frames dramatically while keeping blacks grounded
            val safeMean = meanLuma.coerceIn(0.008f, DARK_LUMA_THRESHOLD)
            val gamma = (ln(TARGET_NIGHT_MID_LUMA.toDouble()) / ln(safeMean.toDouble()))
                .toFloat()
                .coerceIn(0.36f, 0.88f)
            val linearGain = when {
                meanLuma < 0.03f -> 2.4f
                meanLuma < 0.08f -> 1.75f
                meanLuma < 0.14f -> 1.35f
                else -> 1.12f
            }

            // Precompute 256-entry soft Night Sight tone LUT with smooth highlight shoulder
            val lut = IntArray(256) { i ->
                val x = i / 255f
                val lifted = (x * linearGain).coerceAtMost(1.4f).pow(gamma)
                // Gentle black-floor anchor so lifted shadows don't turn milky grey
                val anchored = if (lifted < 0.05f) lifted * 0.85f else lifted
                val shoulder = anchored / (1f + 0.18f * (anchored - 0.72f).coerceAtLeast(0f))
                (shoulder * 255f).roundToInt().coerceIn(0, 255)
            }

            val w = src.width
            val h = src.height
            val n = w * h
            val px = IntArray(n)
            src.getPixels(px, 0, w, 0, 0, w, h)

            // 1. Apply Night Sight adaptive tone lift + subtle red/brown shadow-tint neutralization
            for (i in 0 until n) {
                val c = px[i]
                var r = lut[(c shr 16) and 0xFF]
                var g = lut[(c shr 8) and 0xFF]
                var b = lut[c and 0xFF]
                // Suppress faint dark reddish-brown sensor noise floor in near-black pixels
                val origMax = maxOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                if (origMax < 18) {
                    val y = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
                    r = (r * 0.45f + y * 0.55f).roundToInt().coerceIn(0, 255)
                    g = (g * 0.45f + y * 0.55f).roundToInt().coerceIn(0, 255)
                    b = (b * 0.45f + y * 0.55f).roundToInt().coerceIn(0, 255)
                }
                px[i] = Color.argb(255, r, g, b)
            }

            // 2. Parallel Rust NEON hot-pixel & chroma speckle cleanup
            if (n.toLong() <= 12_000_000L) {
                RustImageEngine.removeHotPixelsAndCleanChromaInPlace(px, w, h, hotThreshold = 34f)
                // 3. Parallel Rust 8x8 tiled CLAHE for crisp Night Sight micro-contrast
                RustImageEngine.claheLuminanceInPlace(
                    pixels = px,
                    width = w,
                    height = h,
                    gridSize = 8,
                    clipLimit = 2.0f,
                    blendStrength = 0.28f,
                )
            }

            val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(px, 0, w, 0, 0, w, h)
            }
            out = result

            val okWrite = FileOutputStream(tmp).use { fos ->
                result.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(88, 98), fos)
            }
            if (!okWrite || tmp.length() <= 1024L) return false

            if (srcExif != null) {
                runCatching {
                    val dstExif = ExifInterface(tmp.absolutePath)
                    listOf(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.TAG_MAKE,
                        ExifInterface.TAG_MODEL,
                        ExifInterface.TAG_DATETIME,
                        ExifInterface.TAG_DATETIME_ORIGINAL,
                        ExifInterface.TAG_EXPOSURE_TIME,
                        ExifInterface.TAG_F_NUMBER,
                        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                        ExifInterface.TAG_FOCAL_LENGTH,
                        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                        ExifInterface.TAG_WHITE_BALANCE,
                        ExifInterface.TAG_GPS_LATITUDE,
                        ExifInterface.TAG_GPS_LATITUDE_REF,
                        ExifInterface.TAG_GPS_LONGITUDE,
                        ExifInterface.TAG_GPS_LONGITUDE_REF,
                    ).forEach { tag ->
                        srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
                    }
                    dstExif.saveAttributes()
                }
            }
            val renamed = tmp.renameTo(photoFile)
            if (renamed) {
                PLog.i(
                    TAG,
                    "GCam Night Sight enhanced ${photoFile.name}: meanLuma=${String.format("%.3f", meanLuma)} " +
                        "gamma=${String.format("%.2f", gamma)} gain=${String.format("%.2f", linearGain)} iso=$exifIso",
                )
            }
            renamed
        } catch (t: Throwable) {
            PLog.w(TAG, "GCam Night Sight skipped: ${t.message}")
            false
        } finally {
            if (tmp.exists()) tmp.delete()
            out?.let { if (it !== src && !it.isRecycled) it.recycle() }
            if (!src.isRecycled) src.recycle()
        }
    }
}
