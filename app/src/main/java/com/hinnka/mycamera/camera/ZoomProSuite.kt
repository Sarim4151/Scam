package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.hinnka.mycamera.utils.PLog
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Universal Zoom & Text-Clarity Pro Suite:
 * 1. Reciprocal shutter-speed floor at high zoom (`1 / (2 × equivFocal)`)
 * 2. Lucky-imaging burst sharpness picker via downsampled Laplacian variance
 * 3. Adaptive edge-gated text-contrast micro-pass (anti-halo, skips flat sky/skin)
 * 4. Hybrid digital-extension zoom geometry (universal helper for driver-capped devices)
 * 5. Full-res 48–200 MP in-sensor crop size selector via [HighResolutionHelper]
 */
object ZoomProSuite {
    private const val TAG = "ZoomProSuite"
    const val SHUTTER_FLOOR_ZOOM_THRESHOLD = 3.0f
    const val TEXT_RESCUE_ZOOM_THRESHOLD = 2.5f
    const val RADAR_ZOOM_THRESHOLD = 5.0f
    const val HYBRID_EXTENSION_FACTOR = 2.5f
    const val HYBRID_MAX_ZOOM_CEILING = 100f

    /**
     * Computes a safe handheld shutter-speed cap in nanoseconds for high-zoom shots
     * using the reciprocal rule `1 / (2 × equivFocal35mm)` clamped to `[1/500s, 1/60s]`.
     */
    fun recommendedShutterCapNs(zoomRatio: Float, baseFocal35mm: Float = 24f): Long? {
        if (!zoomRatio.isFinite() || zoomRatio < SHUTTER_FLOOR_ZOOM_THRESHOLD) return null
        val equivMm = (baseFocal35mm.coerceIn(12f, 120f) * zoomRatio).coerceAtLeast(24f)
        val targetDenom = (2f * equivMm).coerceIn(60f, 500f)
        return (1_000_000_000L / targetDenom.roundToInt().toLong())
    }

    /** Formats a shutter cap in nanoseconds into a short label like `"1/160s"`. */
    fun formatShutterCapLabel(shutterNs: Long): String {
        if (shutterNs <= 0L) return "AUTO"
        val denom = (1_000_000_000.0 / shutterNs.toDouble()).roundToInt().coerceAtLeast(1)
        return "1/${denom}s"
    }

    /**
     * Fast downsampled Laplacian variance sharpness metric for lucky-imaging frame selection.
     * Higher score = sharper edges / less motion blur.
     */
    fun computeLaplacianSharpness(bitmap: Bitmap): Float {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return 0f
        val targetW = 160
        val scale = targetW.toFloat() / max(bitmap.width, bitmap.height).toFloat()
        val w = (bitmap.width * scale).roundToInt().coerceIn(16, 160)
        val h = (bitmap.height * scale).roundToInt().coerceIn(16, 160)
        var scaled: Bitmap? = null
        return try {
            val work = if (bitmap.width == w && bitmap.height == h) bitmap else {
                Bitmap.createScaledBitmap(bitmap, w, h, true).also { scaled = it }
            }
            val px = IntArray(w * h)
            work.getPixels(px, 0, w, 0, 0, w, h)
            com.hinnka.mycamera.nativebridge.RustImageEngine.laplacianSharpness(px, w, h)?.let { return it }
            val luma = FloatArray(w * h)
            for (i in px.indices) {
                val p = px[i]
                luma[i] = 0.299f * ((p shr 16) and 0xFF) +
                    0.587f * ((p shr 8) and 0xFF) +
                    0.114f * (p and 0xFF)
            }
            var sum = 0.0
            var sumSq = 0.0
            var count = 0
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val i = row + x
                    val lap = (luma[i - w] + luma[i + w] + luma[i - 1] + luma[i + 1] - 4f * luma[i]).toDouble()
                    sum += lap
                    sumSq += lap * lap
                    count++
                }
            }
            if (count <= 0) 0f else {
                val mean = sum / count
                (sumSq / count - mean * mean).coerceAtLeast(0.0).toFloat()
            }
        } catch (_: Throwable) {
            0f
        } finally {
            scaled?.let { if (it !== bitmap && !it.isRecycled) it.recycle() }
        }
    }

    /** Rejects motion-blurred burst frames by keeping only the sharpest [keepCount] frames. */
    fun pickSharpestFrames(frames: List<Bitmap>, keepCount: Int = 3): List<Bitmap> {
        if (frames.size <= keepCount || keepCount <= 0) return frames
        return frames
            .map { it to computeLaplacianSharpness(it) }
            .sortedByDescending { it.second }
            .take(keepCount)
            .map { it.first }
    }

    /**
     * Adaptive text-contrast micro-pass:
     * Applies a subtle anti-halo high-pass boost gated by local edge magnitude so
     * thin text strokes and signs pop crisply while flat regions (sky/skin) stay clean.
     */
    fun applyAdaptiveTextContrastRescue(source: Bitmap, strength: Float = 0.35f): Bitmap {
        if (source.isRecycled || source.width < 8 || source.height < 8 || !strength.isFinite() || strength <= 0.01f) return source
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return source

        val w = source.width
        val h = source.height
        val n = w * h
        // Safety cap against OOM on huge 48-50MP frames (~4x ARGB frame footprint)
        if (n.toLong() > 12_000_000L) return source

        return try {
            val px = IntArray(n)
            source.getPixels(px, 0, w, 0, 0, w, h)
            val gain = strength.coerceIn(0f, 0.8f)
            if (com.hinnka.mycamera.nativebridge.RustImageEngine.adaptiveTextContrastRescueInPlace(px, w, h, gain)) {
                // Step 4: subtle bilinear-interpolated tiled CLAHE luminance boost for backlit text/signs
                com.hinnka.mycamera.nativebridge.RustImageEngine.claheLuminanceInPlace(
                    pixels = px,
                    width = w,
                    height = h,
                    gridSize = 8,
                    clipLimit = 1.8f,
                    blendStrength = 0.18f,
                )
                return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(px, 0, w, 0, 0, w, h)
                }
            }
            val out = px.copyOf()

            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val i = row + x
                    val c = px[i]
                    val cr = (c shr 16) and 0xFF
                    val cg = (c shr 8) and 0xFF
                    val cb = c and 0xFF
                    val cl = 0.299f * cr + 0.587f * cg + 0.114f * cb

                    val pL = px[i - 1]; val pR = px[i + 1]
                    val pU = px[i - w]; val pD = px[i + w]
                    val lL = 0.299f * ((pL shr 16) and 0xFF) + 0.587f * ((pL shr 8) and 0xFF) + 0.114f * (pL and 0xFF)
                    val lR = 0.299f * ((pR shr 16) and 0xFF) + 0.587f * ((pR shr 8) and 0xFF) + 0.114f * (pR and 0xFF)
                    val lU = 0.299f * ((pU shr 16) and 0xFF) + 0.587f * ((pU shr 8) and 0xFF) + 0.114f * (pU and 0xFF)
                    val lD = 0.299f * ((pD shr 16) and 0xFF) + 0.587f * ((pD shr 8) and 0xFF) + 0.114f * (pD and 0xFF)

                    val avg = 0.25f * (lL + lR + lU + lD)
                    val detail = cl - avg
                    val absDetail = abs(detail)
                    // Gate out flat noise (< 6) and cap huge halos (> 28)
                    if (absDetail < 6f) continue
                    val mask = ((absDetail - 6f) / 14f).coerceIn(0f, 1f)
                    val delta = (detail * gain * mask).coerceIn(-18f, 18f)

                    val nr = (cr + delta).roundToInt().coerceIn(0, 255)
                    val ng = (cg + delta).roundToInt().coerceIn(0, 255)
                    val nb = (cb + delta).roundToInt().coerceIn(0, 255)
                    out[i] = Color.argb(255, nr, ng, nb)
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(out, 0, w, 0, 0, w, h)
            }
        } catch (e: Throwable) {
            PLog.w(TAG, "Adaptive text contrast skipped: ${e.message}")
            source
        }
    }

    /** Applies [applyAdaptiveTextContrastRescue] atomically to a saved zoomed JPEG, keeping EXIF. */
    fun enhanceFileTextContrast(photoFile: File, zoomRatio: Float, jpegQuality: Int = 95): Boolean {
        if (!zoomRatio.isFinite() || zoomRatio < TEXT_RESCUE_ZOOM_THRESHOLD || !photoFile.exists() || photoFile.length() <= 0L) return false
        val strength = ((zoomRatio - 1.5f) * 0.14f).coerceIn(0.22f, 0.52f)
        val srcExif = runCatching { ExifInterface(photoFile.absolutePath) }.getOrNull()
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val src = BitmapFactory.decodeFile(photoFile.absolutePath, opts) ?: return false
        var enhanced: Bitmap? = null
        return try {
            val out = applyAdaptiveTextContrastRescue(src, strength)
            if (out === src) return false
            enhanced = out
            val tmp = File(photoFile.parentFile, "${photoFile.name}.txt.tmp")
            val compressed = FileOutputStream(tmp).use { fos ->
                out.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(85, 98), fos)
            }
            if (!compressed || tmp.length() <= 1024L) {
                tmp.delete()
                return false
            }
            if (srcExif != null && tmp.exists()) {
                runCatching {
                    val dstExif = ExifInterface(tmp.absolutePath)
                    listOf(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.TAG_MAKE,
                        ExifInterface.TAG_MODEL,
                        ExifInterface.TAG_DATETIME,
                        ExifInterface.TAG_DATETIME_ORIGINAL,
                        ExifInterface.TAG_SUBSEC_TIME,
                        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                        ExifInterface.TAG_EXPOSURE_TIME,
                        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
                        ExifInterface.TAG_F_NUMBER,
                        ExifInterface.TAG_APERTURE_VALUE,
                        ExifInterface.TAG_SHUTTER_SPEED_VALUE,
                        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                        ExifInterface.TAG_FOCAL_LENGTH,
                        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                        ExifInterface.TAG_FLASH,
                        ExifInterface.TAG_METERING_MODE,
                        ExifInterface.TAG_WHITE_BALANCE,
                        ExifInterface.TAG_COLOR_SPACE,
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
            val ok = tmp.length() > 1024L && tmp.renameTo(photoFile)
            if (!ok) tmp.delete()
            ok
        } catch (e: Throwable) {
            PLog.w(TAG, "Text contrast file save failed: ${e.message}")
            false
        } finally {
            enhanced?.let { if (it !== src && !it.isRecycled) it.recycle() }
            if (!src.isRecycled) src.recycle()
        }
    }

    /** Computes a universal hybrid digital-extension max zoom ceiling for devices capped low. */
    fun hybridExtensionMaxZoom(hardwareMaxZoom: Float, enabled: Boolean): Float {
        val hw = hardwareMaxZoom.takeIf { it.isFinite() && it >= 1f } ?: 1f
        if (!enabled) return hw
        return min(HYBRID_MAX_ZOOM_CEILING, max(hw, hw * HYBRID_EXTENSION_FACTOR))
    }

    /** Computes centered crop rectangle for hybrid digital-extension zoom beyond hardware cap. */
    fun computeHybridCropRect(width: Int, height: Int, extraZoom: Float): Rect {
        val z = if (extraZoom.isFinite()) extraZoom.coerceAtLeast(1f) else 1f
        val cw = (width / z).roundToInt().coerceIn(1, width)
        val ch = (height / z).roundToInt().coerceIn(1, height)
        val left = (width - cw) / 2
        val top = (height - ch) / 2
        return Rect(left, top, left + cw, top + ch)
    }

    /**
     * Picks the best full-sensor 48–200 MP stream exposed by Camera2 for crisp
     * in-sensor `2×–4×` crops on devices that advertise high-resolution outputs.
     */
    fun selectInSensorCropSize(characteristics: CameraCharacteristics, targetZoom: Float): Size? {
        if (targetZoom < 1.8f) return null
        val options = HighResolutionHelper.getMegapixelOptions(characteristics)
        return (options.mp48 ?: options.mp24 ?: options.maxResolution)?.size
    }
}
