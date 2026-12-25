package com.hinnka.mycamera.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Built-in, zero-download high-zoom upscaler & structural detail enhancer.
 * Guarantees zoomed photos (e.g. 4x–10x+ digital zoom) never stay stuck at tiny 77KB / low-res
 * outputs even when no external ESRGAN .tflite model is installed. Targets >= 12MP (4000px long edge)
 * dynamically bounded by live free heap.
 */
object ZoomUpscaleEnhancer {

    private val EXIF_TAGS = listOf(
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
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
    )

    private fun luma(c: Int): Float =
        0.2126f * (((c shr 16) and 0xFF) / 255f) +
            0.7152f * (((c shr 8) and 0xFF) / 255f) +
            0.0722f * ((c and 0xFF) / 255f)

    private fun pack(r: Float, g: Float, b: Float): Int {
        val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    /**
     * Upscales and edge-sharpens [photoFile] in-place up to 4000px long edge (~12MP for 4:3)
     * when captured at zoom (>= 1.2x) and saved small/low-res. Preserves EXIF metadata.
     */
    fun ensureHighResZoomPhoto(
        photoFile: File,
        zoomRatio: Float,
        jpegQuality: Int = 95,
        targetLongEdge: Int = 4000,
    ): Boolean {
        if (zoomRatio < 1.2f) return false
        if (!photoFile.exists() || photoFile.length() <= 0L) return false

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoFile.absolutePath, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return false
        val srcLong = max(srcW, srcH)

        // Dynamically bound target edge by free Java heap so low-RAM phones never OOM
        val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(128L * 1024L * 1024L)
        val freeHeap = (maxHeap - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
            .coerceAtLeast(32L * 1024L * 1024L)
        // Reserve room for src Bitmap + dst Bitmap + px IntArray + out IntArray (~24 bytes/px worst case)
        val maxSafePixels = (freeHeap / 24L).coerceIn(2_000_000L, 14_000_000L)
        val aspect = srcW.toFloat() / srcH.toFloat()
        var dstLong = targetLongEdge
        var dstW = if (srcW >= srcH) dstLong else (dstLong * aspect).toInt()
        var dstH = if (srcW >= srcH) (dstLong / aspect).toInt() else dstLong
        while (dstW.toLong() * dstH.toLong() > maxSafePixels && dstLong > 2048) {
            dstLong = (dstLong * 0.85f).toInt()
            dstW = if (srcW >= srcH) dstLong else (dstLong * aspect).toInt()
            dstH = if (srcW >= srcH) (dstLong / aspect).toInt() else dstLong
        }
        val needsUpscale = srcLong < dstLong - 64
        val isTinyFile = photoFile.length() < 450L * 1024L
        if (!needsUpscale && !isTinyFile) return false

        val srcExif = runCatching { ExifInterface(photoFile.absolutePath) }.getOrNull()
        val src = BitmapFactory.decodeFile(
            photoFile.absolutePath,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
        ) ?: return false

        val upscaled = try {
            val candidate = if (needsUpscale) {
                Bitmap.createScaledBitmap(src, max(1, dstW), max(1, dstH), true)
            } else {
                src.copy(Bitmap.Config.ARGB_8888, true) ?: return false
            }
            if (!candidate.isMutable) {
                val mutable = candidate.copy(Bitmap.Config.ARGB_8888, true)
                if (candidate !== src && !candidate.isRecycled) candidate.recycle()
                mutable ?: return false
            } else {
                candidate
            }
        } finally {
            if (!src.isRecycled) src.recycle()
        }

        // Fast edge-aware structural detail sharpening (no halos / no blocky artifacts)
        return try {
            val w = upscaled.width
            val h = upscaled.height
            val px = IntArray(w * h)
            upscaled.getPixels(px, 0, w, 0, 0, w, h)
            val strength = when {
                zoomRatio >= 8f -> 0.88f
                zoomRatio >= 5f -> 0.72f
                else -> 0.56f
            }
            val out = px.copyOf()
            for (y in 1 until h - 1) {
                val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
                for (x in 1 until w - 1) {
                    val c = px[row + x]
                    val n = px[ym + x]; val s = px[yp + x]
                    val l = px[row + x - 1]; val ri = px[row + x + 1]
                    val edge = abs(luma(ri) - luma(l)) + abs(luma(s) - luma(n))
                    // Dampen flat noise regions while crisply rebuilding fine zoom structures
                    val gain = (edge * 3.6f).coerceIn(0f, 1f) * strength
                    if (gain <= 0.03f) continue
                    fun boost(shift: Int): Float {
                        val cv = ((c shr shift) and 0xFF) / 255f
                        val nv = ((n shr shift) and 0xFF) / 255f
                        val sv = ((s shr shift) and 0xFF) / 255f
                        val lv = ((l shr shift) and 0xFF) / 255f
                        val rv = ((ri shr shift) and 0xFF) / 255f
                        val avg = (nv + sv + lv + rv) * 0.25f
                        val lo = min(cv, min(min(nv, sv), min(lv, rv)))
                        val hi = max(cv, max(max(nv, sv), max(lv, rv)))
                        return (cv + (cv - avg) * gain).coerceIn(lo, hi)
                    }
                    out[row + x] = pack(boost(16), boost(8), boost(0))
                }
            }
            upscaled.setPixels(out, 0, w, 0, 0, w, h)

            val q = jpegQuality.coerceIn(92, 98)
            photoFile.outputStream().use { os ->
                upscaled.compress(Bitmap.CompressFormat.JPEG, q, os)
                os.flush()
            }
            if (srcExif != null) {
                val dstExif = ExifInterface(photoFile.absolutePath)
                for (tag in EXIF_TAGS) {
                    srcExif.getAttribute(tag)?.let { v -> dstExif.setAttribute(tag, v) }
                }
                dstExif.saveAttributes()
            }
            true
        } finally {
            if (!upscaled.isRecycled) upscaled.recycle()
        }
    }
}
