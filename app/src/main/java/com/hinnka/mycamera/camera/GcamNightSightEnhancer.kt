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
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) return 1f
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
     * In-memory Night Sight lift & cleanup executed *before* HEIC/JPEG encoding and MediaStore export.
     * Mutates [bitmap] in-place when mutable (otherwise returns a lifted copy).
     * Returns the resulting bitmap (same instance if untouched or mutated in-place).
     */
    fun enhanceBitmapIfDark(
        bitmap: Bitmap,
        isNightMode: Boolean,
        exifIso: Int,
        toneMapStrength: Float = 0.28f,
        shadowsLift: Float = 0.65f,
        highlightGuardStrength: Float = 0.70f,
        gyroMotionRadPerSec: Float = 0f,
        skinSafeFaceRestore: Boolean = true,
    ): Bitmap {
        if (bitmap.isRecycled || bitmap.width < 8 || bitmap.height < 8) return bitmap
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return bitmap
        return try {
            val meanLuma = computeMeanLuma(bitmap)
            val shouldLift = (isNightMode && meanLuma < DARK_LUMA_THRESHOLD) ||
                (exifIso >= 3200 && meanLuma < 0.14f) ||
                meanLuma < 0.08f
            if (!shouldLift) return bitmap

            val safeShadows = shadowsLift.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.65f
            val safeToneMap = toneMapStrength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.28f
            val safeHlGuard = highlightGuardStrength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.70f
            val profile = NightDeviceProfileRegistry.resolveProfile(SensorSpecificTuningState.enabled.value)
            val effectiveShadowLift = minOf(safeShadows, profile.maxShadowLift)
            val safeMean = meanLuma.coerceIn(0.015f, DARK_LUMA_THRESHOLD)
            val liftScale = (0.65f + 0.60f * effectiveShadowLift)
            val targetMid = (TARGET_NIGHT_MID_LUMA * liftScale).coerceIn(0.16f, 0.36f)
            // Keep gamma floor >= 0.58 so near-zero sensor read noise is NOT stretched into purple static.
            val gamma = (ln(targetMid.toDouble()) / ln(safeMean.toDouble()))
                .toFloat()
                .coerceIn(0.58f, 0.92f)
            val linearGain = (when {
                meanLuma < 0.03f -> 1.35f
                meanLuma < 0.08f -> 1.28f
                meanLuma < 0.14f -> 1.20f
                else -> 1.08f
            }) * (0.85f + 0.30f * effectiveShadowLift)

            val hlRoll = if (safeHlGuard <= 0.001f) 0f else (0.08f + 0.42f * safeHlGuard)
            val lut = IntArray(256) { i ->
                val x = i / 255f
                val lifted = (x * linearGain).coerceAtMost(1.45f).pow(gamma)
                val skyWeight = ((lifted - 0.02f) / 0.07f).coerceIn(0f, 1f)
                val anchored = lifted * (0.68f + 0.32f * skyWeight)
                val shoulder = if (hlRoll <= 0f) anchored else (anchored / (1f + hlRoll * (anchored - 0.68f).coerceAtLeast(0f)))
                (shoulder * 255f).roundToInt().coerceIn(0, 255)
            }

            val n = bitmap.width.toLong() * bitmap.height.toLong()
            if (n <= 0L || n > 16_800_000L) return bitmap
            val workBmp = if (bitmap.config == Bitmap.Config.ARGB_8888 && bitmap.isMutable) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return bitmap
            }
            val w = workBmp.width
            val h = workBmp.height
            val px = IntArray(n.toInt())
            workBmp.getPixels(px, 0, w, 0, 0, w, h)

            if (!RustImageEngine.nightToneLiftInPlace(px, w, h, lut)) {
                for (i in px.indices) {
                    val c = px[i]
                    var r = lut[(c shr 16) and 0xFF]
                    var g = lut[(c shr 8) and 0xFF]
                    var b = lut[c and 0xFF]
                    val origMax = maxOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                    if (origMax < 28) {
                        val y = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
                        r = (r * 0.25f + y * 0.75f).roundToInt().coerceIn(0, 255)
                        g = (g * 0.25f + y * 0.75f).roundToInt().coerceIn(0, 255)
                        b = (b * 0.25f + y * 0.75f).roundToInt().coerceIn(0, 255)
                    }
                    px[i] = Color.argb(255, r, g, b)
                }
            }
            RustImageEngine.removeHotPixelsAndCleanChromaInPlace(px, w, h, hotThreshold = profile.hotPixelThreshold)
            if (skinSafeFaceRestore) {
                applySkinSafeNightRestore(px, w, h)
            }
            if (gyroMotionRadPerSec in 0.025f..0.35f) {
                val deblurStrength = ((gyroMotionRadPerSec - 0.02f) / 0.25f).coerceIn(0.20f, 0.65f)
                RustImageEngine.motionDeblurInPlace(px, w, h, strength = deblurStrength)
            }
            val claheBlend = safeToneMap.coerceIn(0f, 0.85f)
            if (claheBlend > 0.02f) {
                RustImageEngine.claheLuminanceInPlace(
                    pixels = px,
                    width = w,
                    height = h,
                    gridSize = 8,
                    clipLimit = 1.6f + 1.4f * claheBlend,
                    blendStrength = claheBlend,
                )
            }
            workBmp.setPixels(px, 0, w, 0, 0, w, h)
            PLog.i(
                TAG,
                "In-memory Night Sight lifted bitmap ${w}x$h: meanLuma=${String.format("%.3f", meanLuma)} " +
                    "gamma=${String.format("%.2f", gamma)} gain=${String.format("%.2f", linearGain)} iso=$exifIso",
            )
            workBmp
        } catch (t: Throwable) {
            PLog.w(TAG, "In-memory Night Sight skipped: ${t.message}")
            bitmap
        }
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
        toneMapStrength: Float = 0.28f,
        shadowsLift: Float = 0.65f,
        highlightGuardStrength: Float = 0.70f,
        gyroMotionRadPerSec: Float = 0f,
        skinSafeFaceRestore: Boolean = true,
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
        while (maxEdge / sample > 5120) sample *= 2

        val src = BitmapFactory.decodeFile(
            photoFile.absolutePath,
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
                inSampleSize = sample
            },
        ) ?: return false

        val tmp = File(photoFile.absoluteFile.parentFile, "${photoFile.name}.night.tmp")
        var out: Bitmap? = null
        return try {
            val meanLuma = computeMeanLuma(src)
            val shouldLift = (isNightMode && meanLuma < DARK_LUMA_THRESHOLD) ||
                (exifIso >= 3200 && meanLuma < 0.14f) ||
                meanLuma < 0.06f
            if (!shouldLift) return false

            val safeShadows = shadowsLift.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.65f
            val safeToneMap = toneMapStrength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.28f
            val safeHlGuard = highlightGuardStrength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.70f
            val profile = NightDeviceProfileRegistry.resolveProfile(SensorSpecificTuningState.enabled.value)
            val effectiveShadowLift = minOf(safeShadows, profile.maxShadowLift)
            // Adaptive gamma + gain: lifts pitch-dark 0.01-0.08 frames dramatically while keeping blacks grounded
            val safeMean = meanLuma.coerceIn(0.008f, DARK_LUMA_THRESHOLD)
            val liftScale = (0.55f + 0.90f * effectiveShadowLift)
            val targetMid = (TARGET_NIGHT_MID_LUMA * liftScale).coerceIn(0.18f, 0.44f)
            val gamma = (ln(targetMid.toDouble()) / ln(safeMean.toDouble()))
                .toFloat()
                .coerceIn(0.36f, 0.90f)
            val linearGain = (when {
                meanLuma < 0.03f -> 2.4f
                meanLuma < 0.08f -> 1.75f
                meanLuma < 0.14f -> 1.35f
                else -> 1.12f
            }) * (0.80f + 0.40f * effectiveShadowLift)

            // Shadow-safe tone LUT with sky/black-floor anchor + streetlight highlight roll-off
            val hlRoll = if (safeHlGuard <= 0.001f) 0f else (0.08f + 0.42f * safeHlGuard)
            val lut = IntArray(256) { i ->
                val x = i / 255f
                val lifted = (x * linearGain).coerceAtMost(1.45f).pow(gamma)
                // Smooth black-floor anchor so deep night skies remain rich black instead of milky grey
                val skyWeight = ((lifted - 0.02f) / 0.07f).coerceIn(0f, 1f)
                val anchored = lifted * (0.68f + 0.32f * skyWeight)
                val shoulder = if (hlRoll <= 0f) anchored else (anchored / (1f + hlRoll * (anchored - 0.68f).coerceAtLeast(0f)))
                (shoulder * 255f).roundToInt().coerceIn(0, 255)
            }

            val w = src.width
            val h = src.height
            val n = w * h
            val px = IntArray(n)
            src.getPixels(px, 0, w, 0, 0, w, h)

            // 1. Single-copy fused Night Sight Rust (`rayon`) pass: tone lift + shadow tint + skin balance
            //    + hot-pixel/chroma cleanup + optional 8x8 CLAHE (saves ~6x 48MB JNI copies per 12MP shot).
            val claheBlend = safeToneMap.coerceIn(0f, 0.85f)
            val allInOneRustOk = n.toLong() <= 16_800_000L && RustImageEngine.nightSightFusedInPlace(
                pixels = px,
                width = w,
                height = h,
                lut = lut,
                skinRestore = skinSafeFaceRestore,
                hotThreshold = profile.hotPixelThreshold,
                claheBlend = claheBlend,
                claheClip = 1.6f + 1.4f * claheBlend,
            )
            if (allInOneRustOk) {
                if (gyroMotionRadPerSec in 0.025f..0.35f) {
                    val deblurStrength = ((gyroMotionRadPerSec - 0.02f) / 0.25f).coerceIn(0.20f, 0.65f)
                    RustImageEngine.motionDeblurInPlace(px, w, h, strength = deblurStrength)
                }
            } else {
                val fusedRustOk = RustImageEngine.nightToneLiftAndSkinInPlace(px, w, h, lut, skinSafeFaceRestore)
                if (!fusedRustOk && !RustImageEngine.nightToneLiftInPlace(px, w, h, lut)) {
                    for (i in 0 until n) {
                        val c = px[i]
                        var r = lut[(c shr 16) and 0xFF]
                        var g = lut[(c shr 8) and 0xFF]
                        var b = lut[c and 0xFF]
                        val origMax = maxOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                        if (origMax < 28) {
                            val y = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
                            r = (r * 0.25f + y * 0.75f).roundToInt().coerceIn(0, 255)
                            g = (g * 0.25f + y * 0.75f).roundToInt().coerceIn(0, 255)
                            b = (b * 0.25f + y * 0.75f).roundToInt().coerceIn(0, 255)
                        }
                        px[i] = Color.argb(255, r, g, b)
                    }
                }
                if (n.toLong() <= 16_800_000L) {
                    RustImageEngine.removeHotPixelsAndCleanChromaInPlace(px, w, h, hotThreshold = profile.hotPixelThreshold)
                    if (skinSafeFaceRestore && !fusedRustOk) {
                        applySkinSafeNightRestore(px, w, h)
                    }
                    if (gyroMotionRadPerSec in 0.025f..0.35f) {
                        val deblurStrength = ((gyroMotionRadPerSec - 0.02f) / 0.25f).coerceIn(0.20f, 0.65f)
                        RustImageEngine.motionDeblurInPlace(px, w, h, strength = deblurStrength)
                    }
                    if (claheBlend > 0.02f) {
                        RustImageEngine.claheLuminanceInPlace(
                            pixels = px,
                            width = w,
                            height = h,
                            gridSize = 8,
                            clipLimit = 1.6f + 1.4f * claheBlend,
                            blendStrength = claheBlend,
                        )
                    }
                }
            }

            val result = if (src.isMutable) {
                src.setPixels(px, 0, w, 0, 0, w, h)
                src
            } else {
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(px, 0, w, 0, 0, w, h)
                }
            }
            out = if (result !== src) result else null

            val okWrite = FileOutputStream(tmp).use { fos ->
                result.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(90, 100), fos)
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
            val renamed = tmp.renameTo(photoFile) || runCatching {
                tmp.copyTo(photoFile, overwrite = true)
                tmp.delete()
                true
            }.getOrDefault(false)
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

    private fun applySkinSafeNightRestore(px: IntArray, width: Int, height: Int) {
        if (width < 4 || height < 4) return
        // Mildly tame overly orange/magenta shadow skin casts without flattening texture
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            // Simple YCbCr skin-tone envelope
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            if (y < 28f || y > 235f) continue
            val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
            if (cb in 77f..127f && cr in 133f..173f) {
                val nr = (r * 0.94f + y * 0.06f).roundToInt().coerceIn(0, 255)
                val ng = (g * 0.96f + y * 0.04f).roundToInt().coerceIn(0, 255)
                val nb = (b * 0.94f + y * 0.06f).roundToInt().coerceIn(0, 255)
                px[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }
}
