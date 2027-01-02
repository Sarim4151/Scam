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

    private val sharpenWorkers: Int by lazy {
        Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    }

    private val sharpenExecutor: java.util.concurrent.ExecutorService by lazy {
        val nextId = java.util.concurrent.atomic.AtomicInteger(1)
        java.util.concurrent.Executors.newFixedThreadPool(sharpenWorkers) { r ->
            Thread(r, "ScamZoomSharp-${nextId.getAndIncrement()}").apply { isDaemon = true }
        }
    }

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
        // Never waste time re-decoding/re-encoding an already crisp 12MP capture just because
        // the scene (e.g. night sky or minimalist wall) compressed cleanly under 450 KB.
        val isTinyLowResFile = photoFile.length() < 220L * 1024L && srcLong < 3200
        if (!needsUpscale && !isTinyLowResFile) return false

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
            val workers = sharpenWorkers
            val rowsPerWorker = ((h - 2) + workers - 1) / workers
            val latch = java.util.concurrent.CountDownLatch(workers)
            val firstErr = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            for (workerIdx in 0 until workers) {
                val yStart = 1 + workerIdx * rowsPerWorker
                val yEnd = min(h - 1, yStart + rowsPerWorker)
                if (yStart >= yEnd) {
                    latch.countDown()
                    continue
                }
                try {
                    sharpenExecutor.execute {
                        try {
                            for (y in yStart until yEnd) {
                                if (firstErr.get() != null) break
                                val ym = (y - 1) * w; val row = y * w; val yp = (y + 1) * w
                                for (x in 1 until w - 1) {
                                    val c = px[row + x]
                                    val n = px[ym + x]; val s = px[yp + x]
                                    val l = px[row + x - 1]; val ri = px[row + x + 1]
                                    val gEdge = abs(((ri shr 8) and 0xFF) - ((l shr 8) and 0xFF)) +
                                        abs(((s shr 8) and 0xFF) - ((n shr 8) and 0xFF))
                                    if (gEdge < 4) continue
                                    val gain = (gEdge * (3.6f / 255f)).coerceIn(0f, 1f) * strength
                                    if (gain <= 0.03f) continue
                                    val rC = (c shr 16) and 0xFF; val gC = (c shr 8) and 0xFF; val bC = c and 0xFF
                                    val rN = (n shr 16) and 0xFF; val gN = (n shr 8) and 0xFF; val bN = n and 0xFF
                                    val rS = (s shr 16) and 0xFF; val gS = (s shr 8) and 0xFF; val bS = s and 0xFF
                                    val rL = (l shr 16) and 0xFF; val gL = (l shr 8) and 0xFF; val bL = l and 0xFF
                                    val rR = (ri shr 16) and 0xFF; val gR = (ri shr 8) and 0xFF; val bR = ri and 0xFF
                                    val rLo = min(rC, min(min(rN, rS), min(rL, rR)))
                                    val rHi = max(rC, max(max(rN, rS), max(rL, rR)))
                                    val gLo = min(gC, min(min(gN, gS), min(gL, gR)))
                                    val gHi = max(gC, max(max(gN, gS), max(gL, gR)))
                                    val bLo = min(bC, min(min(bN, bS), min(bL, bR)))
                                    val bHi = max(bC, max(max(bN, bS), max(bL, bR)))
                                    val rOut = (rC + (rC - (rN + rS + rL + rR) * 0.25f) * gain).toInt().coerceIn(rLo, rHi)
                                    val gOut = (gC + (gC - (gN + gS + gL + gR) * 0.25f) * gain).toInt().coerceIn(gLo, gHi)
                                    val bOut = (bC + (bC - (bN + bS + bL + bR) * 0.25f) * gain).toInt().coerceIn(bLo, bHi)
                                    out[row + x] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                                }
                            }
                        } catch (t: Throwable) {
                            firstErr.compareAndSet(null, t)
                        } finally {
                            latch.countDown()
                        }
                    }
                } catch (t: Throwable) {
                    firstErr.compareAndSet(null, t)
                    latch.countDown()
                }
            }
            latch.await()
            firstErr.get()?.let { throw it }
            upscaled.setPixels(out, 0, w, 0, 0, w, h)

            val q = jpegQuality.coerceIn(92, 98)
            val tmpFile = File(photoFile.parentFile, "${photoFile.name}.zoom_tmp")
            try {
                tmpFile.outputStream().use { os ->
                    upscaled.compress(Bitmap.CompressFormat.JPEG, q, os)
                    os.flush()
                }
                if (srcExif != null) {
                    val dstExif = ExifInterface(tmpFile.absolutePath)
                    for (tag in EXIF_TAGS) {
                        srcExif.getAttribute(tag)?.let { v -> dstExif.setAttribute(tag, v) }
                    }
                    dstExif.saveAttributes()
                }
                if (!tmpFile.renameTo(photoFile)) {
                    tmpFile.copyTo(photoFile, overwrite = true)
                    tmpFile.delete()
                }
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
            true
        } finally {
            if (!upscaled.isRecycled) upscaled.recycle()
        }
    }
}
