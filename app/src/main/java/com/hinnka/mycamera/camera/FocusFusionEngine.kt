package com.hinnka.mycamera.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class FocusFusionPresetMode(val label: String, val subtitle: String, val defaultFrames: Int) {
    SMART_AUTO("Smart Auto", "Balanced sweep tuned to subject depth", 7),
    AUTO("Auto", "General near-to-far sharpness blend", 7),
    MACRO("Macro", "Dense near-field spacing for tiny subjects", 9),
    PRO("Pro", "Full manual range, spacing & alignment", 9),
}

enum class FocusPlaneSpacing(val label: String) {
    UNIFORM("Uniform"),
    NEAR_DETAIL("Near detail"),
    FAR_DETAIL("Far detail"),
}

enum class FocusFusionPhase {
    IDLE,
    CAPTURING,
    REVIEW,
    MERGING,
    DONE,
    ERROR,
}

data class FocusFusionConfig(
    val mode: FocusFusionPresetMode = FocusFusionPresetMode.AUTO,
    val frameCount: Int = 7,
    val farFraction: Float = 0f,
    val nearFraction: Float = 1f,
    val spacing: FocusPlaneSpacing = FocusPlaneSpacing.UNIFORM,
    val sweepNearToFar: Boolean = false,
    val alignFrames: Boolean = true,
    val autoCropBorders: Boolean = true,
    val aiDepthOverlay: Boolean = false,
    val compensateFocusBreathing: Boolean = true,
    val exportHeroPair: Boolean = false,
    val autoSkipBlurryFrames: Boolean = true,
) {
    fun withModeDefaults(newMode: FocusFusionPresetMode): FocusFusionConfig = when (newMode) {
        FocusFusionPresetMode.SMART_AUTO -> copy(
            mode = newMode,
            frameCount = 7,
            farFraction = 0.05f,
            nearFraction = 0.90f,
            spacing = FocusPlaneSpacing.NEAR_DETAIL,
            alignFrames = true,
        )
        FocusFusionPresetMode.AUTO -> copy(
            mode = newMode,
            frameCount = 7,
            farFraction = 0f,
            nearFraction = 1f,
            spacing = FocusPlaneSpacing.UNIFORM,
            alignFrames = true,
        )
        FocusFusionPresetMode.MACRO -> copy(
            mode = newMode,
            frameCount = 9,
            farFraction = 0.45f,
            nearFraction = 1f,
            spacing = FocusPlaneSpacing.NEAR_DETAIL,
            sweepNearToFar = true,
            alignFrames = true,
        )
        FocusFusionPresetMode.PRO -> copy(mode = newMode)
    }
}

data class FocusFusionFrame(
    val index: Int,
    val focusDiopter: Float,
    val distanceLabel: String,
    val file: File,
    val included: Boolean = true,
    val isAnchor: Boolean = false,
)

data class FocusFusionState(
    val phase: FocusFusionPhase = FocusFusionPhase.IDLE,
    val config: FocusFusionConfig = FocusFusionConfig(),
    val capturedCount: Int = 0,
    val totalCount: Int = 0,
    val frames: List<FocusFusionFrame> = emptyList(),
    val lastSavedUri: Uri? = null,
    val lastElapsedMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val isBusy: Boolean
        get() = phase == FocusFusionPhase.CAPTURING || phase == FocusFusionPhase.MERGING
    val selectedCount: Int
        get() = frames.count { it.included }
}

/**
 * Fast, lightweight Focus Fusion (focus stacking) engine.
 *
 * Upgrades over plain Laplacian stackers:
 * - Hybrid Sobel + Laplacian sharpness energy (crisper edges, less noise boost)
 * - Fast 128px coarse translation alignment against the locked anchor frame
 * - 3x3 box-smoothed feather weights (eliminates abrupt halo seams)
 * - Optional border auto-crop after handheld shift compensation
 * - Streaming single-frame-at-a-time processing (low RAM, RAM-guarded up to 3072px)
 * - Full EXIF preservation + MediaStore `IS_PENDING` atomic save
 */
object FocusFusionEngine {
    private const val TAG = "FocusFusionEngine"
    private const val MAX_LONG_EDGE = 3072
    private const val ALIGN_SIZE = 128
    private const val ALIGN_SEARCH_PX = 8 // in 128px space (~6% frame shift allowance)

    /** Lightweight scratch buffer pool reused across Focus Fusion / Silk Water bursts to cut GC pauses. */
    private class ScratchBuffers(val n: Int) {
        val accR = FloatArray(n)
        val accG = FloatArray(n)
        val accB = FloatArray(n)
        val accW = FloatArray(n)
        val pxBuf = IntArray(n)
        val lumBuf = FloatArray(n)
        val energyBuf = FloatArray(n)
        val smoothBuf = FloatArray(n)

        fun clearAccumulators() {
            accR.fill(0f)
            accG.fill(0f)
            accB.fill(0f)
            accW.fill(0f)
            energyBuf.fill(0f)
            smoothBuf.fill(0f)
        }
    }

    @Volatile
    private var cachedScratch: ScratchBuffers? = null

    @Synchronized
    private fun acquireScratch(n: Int): ScratchBuffers {
        val cur = cachedScratch
        // Exclusive checkout prevents concurrent calls from corrupting each other's arrays.
        return if (cur != null && cur.n == n) {
            cachedScratch = null
            cur.clearAccumulators()
            cur
        } else {
            ScratchBuffers(n)
        }
    }

    @Synchronized
    private fun releaseScratch(buf: ScratchBuffers) {
        if (cachedScratch == null && buf.n <= 8_000_000) {
            cachedScratch = buf
        }
    }

    fun formatDiopterDistance(diopter: Float): String {
        if (!diopter.isFinite() || diopter <= 0.08f) return "∞"
        val cm = 100f / diopter
        return when {
            cm >= 100f -> String.format(Locale.US, "%.1f m", cm / 100f)
            else -> String.format(Locale.US, "%.1f cm", cm)
        }
    }

    /**
     * Smart DoF / hyperfocal step calculator: estimates the minimum frames needed
     * for smooth overlapping sharpness across the requested diopter travel.
     */
    fun recommendStepCount(
        minFocusDiopter: Float,
        farFraction: Float,
        nearFraction: Float,
        apertureFStop: Float = 1.8f,
    ): Int {
        val limit = minFocusDiopter.takeIf { it.isFinite() && it > 0.1f } ?: 10f
        val spanDiopters = ((nearFraction - farFraction).coerceIn(0.05f, 1f)) * limit
        // Typical mobile sensor (~1/1.95"–1/1.5", CoC ≈ 0.005mm, f≈5mm) gives ~0.65–1.3D DoF per step
        val safeAperture = apertureFStop.takeIf { it.isFinite() && it > 0f } ?: 1.8f
        val stepDoF = (0.75f * (safeAperture / 1.8f)).coerceIn(0.55f, 1.8f)
        val raw = (spanDiopters / stepDoF).roundToInt() + 1
        return raw.coerceIn(5, 15)
    }

    /** Fast sharpness score used to auto-uncheck shaken/blurry frames in Review. */
    fun scoreFrameSharpness(file: File): Float = runCatching {
        val bmp = decodeOriented(file, 384) ?: return@runCatching 0f
        try {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            var sum = 0.0
            var count = 0
            for (y in 2 until h - 2 step 2) {
                val row = y * w
                for (x in 2 until w - 2 step 2) {
                    val idx = row + x
                    val c = px[idx]
                    val l = 0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)
                    val cx = px[idx + 1]
                    val lx = 0.299f * ((cx shr 16) and 0xFF) + 0.587f * ((cx shr 8) and 0xFF) + 0.114f * (cx and 0xFF)
                    val cy = px[idx + w]
                    val ly = 0.299f * ((cy shr 16) and 0xFF) + 0.587f * ((cy shr 8) and 0xFF) + 0.114f * (cy and 0xFF)
                    val g = abs(l - lx) + abs(l - ly)
                    sum += g * g
                    count++
                }
            }
            if (count > 0) (sum / count).toFloat() else 0f
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }.getOrDefault(0f)

    /** One-tap standalone export of a single focus plane from the Review screen. */
    suspend fun saveSinglePlane(
        context: Context,
        frame: FocusFusionFrame,
        jpegQuality: Int = 96,
    ): Uri? = withContext(Dispatchers.IO) {
        val bmp = decodeOriented(frame.file, MAX_LONG_EDGE) ?: return@withContext null
        try {
            saveWithExif(context, bmp, frame.file, jpegQuality, prefix = "SCAM_PLANE")
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    /**
     * Handheld Long-Exposure Silk Water ND Stack: aligns & averages multiple fast frames
     * into one smooth motion-blurred exposure without needing a tripod.
     */
    suspend fun averageStackAndSave(
        context: Context,
        files: List<File>,
        jpegQuality: Int = 96,
    ): Uri? = withContext(Dispatchers.IO) {
        val valid = files.filter { it.isFile && it.length() > 0L }
        if (valid.size < 2) return@withContext null
        val maxEdge = DeviceCapabilityProfile.recommendedProcessingEdge(context, valid.size).coerceIn(1280, 2560)
        val anchorFile = valid[0]
        var anchorBmp: Bitmap? = null
        var outBmp: Bitmap? = null
        try {
            anchorBmp = decodeOriented(anchorFile, maxEdge) ?: return@withContext null
            val w = anchorBmp.width
            val h = anchorBmp.height
            val n = w * h
            val accR = FloatArray(n)
            val accG = FloatArray(n)
            val accB = FloatArray(n)
            val pxBuf = IntArray(n)
            val thumbW = (w * (ALIGN_SIZE.toFloat() / maxOf(w, h))).roundToInt().coerceAtLeast(16)
            val thumbH = (h * (ALIGN_SIZE.toFloat() / maxOf(w, h))).roundToInt().coerceAtLeast(16)
            val anchorThumb = buildLumaThumb(anchorBmp, thumbW, thumbH)
            var count = 0
            for (f in valid) {
                val decoded = if (f === anchorFile) anchorBmp else decodeOriented(f, maxEdge) ?: continue
                var scaled: Bitmap? = null
                try {
                    val bmp = if (decoded.width != w || decoded.height != h) {
                        Bitmap.createScaledBitmap(decoded, w, h, true).also { scaled = it }
                    } else decoded
                    bmp.getPixels(pxBuf, 0, w, 0, 0, w, h)
                    var dx = 0
                    var dy = 0
                    if (f !== anchorFile) {
                        val thumb = buildLumaThumb(bmp, thumbW, thumbH)
                        val res = estimateTranslationWithError(anchorThumb, thumb, thumbW, thumbH)
                        dx = (res.first.toFloat() * w / thumbW).roundToInt().coerceIn(-w / 14, w / 14)
                        dy = (res.second.toFloat() * h / thumbH).roundToInt().coerceIn(-h / 14, h / 14)
                    }
                    for (y in 0 until h) {
                        val sy = (y - dy).coerceIn(0, h - 1)
                        val dstRow = y * w
                        val srcRow = sy * w
                        for (x in 0 until w) {
                            val sx = (x - dx).coerceIn(0, w - 1)
                            val c = pxBuf[srcRow + sx]
                            val di = dstRow + x
                            accR[di] += (c shr 16) and 0xFF
                            accG[di] += (c shr 8) and 0xFF
                            accB[di] += c and 0xFF
                        }
                    }
                    count++
                } finally {
                    scaled?.let { if (!it.isRecycled) it.recycle() }
                    if (f !== anchorFile && !decoded.isRecycled) decoded.recycle()
                }
            }
            if (count < 2) return@withContext null
            val inv = 1f / count.toFloat()
            val outPx = IntArray(n) { i ->
                Color.argb(
                    255,
                    (accR[i] * inv + 0.5f).toInt().coerceIn(0, 255),
                    (accG[i] * inv + 0.5f).toInt().coerceIn(0, 255),
                    (accB[i] * inv + 0.5f).toInt().coerceIn(0, 255),
                )
            }
            outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(outPx, 0, w, 0, 0, w, h) }
            saveWithExif(context, outBmp, anchorFile, jpegQuality, prefix = "SCAM_SILKWATER")
        } catch (e: Throwable) {
            PLog.e(TAG, "Silk Water stack failed", e)
            null
        } finally {
            outBmp?.let { if (!it.isRecycled) it.recycle() }
            anchorBmp?.let { if (!it.isRecycled && it !== outBmp) it.recycle() }
        }
    }

    /**
     * Reflect-Cut Window / Aquarium Glare Suppression Stack: aligns micro-shifted frames
     * and blends toward lower-glare pixels (suppressing bright moving specular reflections).
     */
    suspend fun glareSuppressStackAndSave(
        context: Context,
        files: List<File>,
        jpegQuality: Int = 96,
    ): Uri? = withContext(Dispatchers.IO) {
        val valid = files.filter { it.isFile && it.length() > 0L }
        if (valid.size < 2) return@withContext null
        val maxEdge = DeviceCapabilityProfile.recommendedProcessingEdge(context, valid.size).coerceIn(1280, 2560)
        val anchorFile = valid[0]
        var anchorBmp: Bitmap? = null
        var outBmp: Bitmap? = null
        try {
            anchorBmp = decodeOriented(anchorFile, maxEdge) ?: return@withContext null
            val w = anchorBmp.width
            val h = anchorBmp.height
            val n = w * h
            val bestPx = IntArray(n)
            val bestLum = FloatArray(n) { Float.MAX_VALUE }
            val pxBuf = IntArray(n)
            val thumbW = (w * (ALIGN_SIZE.toFloat() / maxOf(w, h))).roundToInt().coerceAtLeast(16)
            val thumbH = (h * (ALIGN_SIZE.toFloat() / maxOf(w, h))).roundToInt().coerceAtLeast(16)
            val anchorThumb = buildLumaThumb(anchorBmp, thumbW, thumbH)
            for (f in valid) {
                val decoded = if (f === anchorFile) anchorBmp else decodeOriented(f, maxEdge) ?: continue
                var scaled: Bitmap? = null
                try {
                    val bmp = if (decoded.width != w || decoded.height != h) {
                        Bitmap.createScaledBitmap(decoded, w, h, true).also { scaled = it }
                    } else decoded
                    bmp.getPixels(pxBuf, 0, w, 0, 0, w, h)
                    var dx = 0
                    var dy = 0
                    if (f !== anchorFile) {
                        val thumb = buildLumaThumb(bmp, thumbW, thumbH)
                        val res = estimateTranslationWithError(anchorThumb, thumb, thumbW, thumbH)
                        dx = (res.first.toFloat() * w / thumbW).roundToInt().coerceIn(-w / 14, w / 14)
                        dy = (res.second.toFloat() * h / thumbH).roundToInt().coerceIn(-h / 14, h / 14)
                    }
                    for (y in 0 until h) {
                        val sy = (y - dy).coerceIn(0, h - 1)
                        val dstRow = y * w
                        val srcRow = sy * w
                        for (x in 0 until w) {
                            val sx = (x - dx).coerceIn(0, w - 1)
                            val c = pxBuf[srcRow + sx]
                            val lum = 0.2126f * ((c shr 16) and 0xFF) +
                                0.7152f * ((c shr 8) and 0xFF) +
                                0.0722f * (c and 0xFF)
                            val di = dstRow + x
                            if (lum < bestLum[di]) {
                                bestLum[di] = lum
                                bestPx[di] = c
                            }
                        }
                    }
                } finally {
                    scaled?.let { if (!it.isRecycled) it.recycle() }
                    if (f !== anchorFile && !decoded.isRecycled) decoded.recycle()
                }
            }
            outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(bestPx, 0, w, 0, 0, w, h) }
            saveWithExif(context, outBmp, anchorFile, jpegQuality, prefix = "SCAM_REFLECTCUT")
        } catch (e: Throwable) {
            PLog.e(TAG, "Reflect-Cut stack failed", e)
            null
        } finally {
            outBmp?.let { if (!it.isRecycled) it.recycle() }
            anchorBmp?.let { if (!it.isRecycled && it !== outBmp) it.recycle() }
        }
    }

    fun buildFocusSteps(minFocusDiopter: Float, config: FocusFusionConfig): List<Float> {
        val limit = minFocusDiopter.takeIf { it.isFinite() && it > 0.1f } ?: 10f
        val count = config.frameCount.coerceIn(3, 15)
        val farF = config.farFraction.coerceIn(0f, 0.95f)
        val nearF = config.nearFraction.coerceIn(farF + 0.05f, 1f)
        val farD = farF * limit
        val nearD = nearF * limit

        val steps = (0 until count).map { i ->
            val u = if (count <= 1) 0f else i.toFloat() / (count - 1).toFloat()
            val eased = when (config.spacing) {
                FocusPlaneSpacing.UNIFORM -> u
                // Bias steps closer to near end (index u=1) for macro/near subjects
                FocusPlaneSpacing.NEAR_DETAIL -> 1f - (1f - u).pow(1.55f)
                // Bias steps closer to far/infinity end (index u=0) for landscapes
                FocusPlaneSpacing.FAR_DETAIL -> u.pow(1.55f)
            }
            (farD + (nearD - farD) * eased).coerceIn(0f, limit)
        }
        return if (config.sweepNearToFar) steps.reversed() else steps
    }

    data class BlendResult(
        val uri: Uri?,
        val elapsedMs: Long,
        val mergedCount: Int,
        val error: String? = null,
        val heroUri: Uri? = null,
    )

    suspend fun blendAndSave(
        context: Context,
        frames: List<FocusFusionFrame>,
        config: FocusFusionConfig,
        jpegQuality: Int = 96,
    ): BlendResult = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()
        val selected = frames.filter { it.included && it.file.isFile && it.file.length() > 0L }
        if (selected.size < 2) {
            return@withContext BlendResult(null, 0L, selected.size, "Select at least 2 frames to blend")
        }

        val anchor = selected.firstOrNull { it.isAnchor } ?: selected[selected.size / 2]
        val recommended = DeviceCapabilityProfile.recommendedProcessingEdge(context, selected.size)
        val maxEdge = recommended.coerceIn(1280, MAX_LONG_EDGE)

        var anchorBmp: Bitmap? = null
        var anchorThumb: FloatArray? = null
        var anchorThumbW = 0
        var anchorThumbH = 0
        var outBmp: Bitmap? = null
        var scratchRef: ScratchBuffers? = null
        try {
            anchorBmp = decodeOriented(anchor.file, maxEdge)
                ?: return@withContext BlendResult(null, 0L, 0, "Could not decode anchor frame")
            val w = anchorBmp.width
            val h = anchorBmp.height
            val n = w * h

            val scratch = acquireScratch(n).also { scratchRef = it }
            val accR = scratch.accR
            val accG = scratch.accG
            val accB = scratch.accB
            val accW = scratch.accW

            val pxBuf = scratch.pxBuf
            val lumBuf = scratch.lumBuf
            val energyBuf = scratch.energyBuf
            val smoothBuf = scratch.smoothBuf

            if (config.alignFrames) {
                val scale = ALIGN_SIZE.toFloat() / maxOf(w, h).toFloat()
                anchorThumbW = (w * scale).roundToInt().coerceAtLeast(16)
                anchorThumbH = (h * scale).roundToInt().coerceAtLeast(16)
                anchorThumb = buildLumaThumb(anchorBmp, anchorThumbW, anchorThumbH)
            }

            var pyramidSession: PyramidFocusStacker.Session? =
                if (w >= 16 && h >= 16 && n.toLong() <= 16_800_000L) {
                    PyramidFocusStacker.Session(w, h)
                } else null
            var pyramidFailed = false

            var maxAbsShiftX = 0
            var maxAbsShiftY = 0
            var usedCount = 0
            var fallbackCount = 0

            for (frame in selected) {
                val isAnchorFrame = frame === anchor
                val decoded = if (isAnchorFrame) anchorBmp else decodeOriented(frame.file, maxEdge) ?: continue
                var scaled: Bitmap? = null
                try {
                    val bmp = if (decoded.width != w || decoded.height != h) {
                        Bitmap.createScaledBitmap(decoded, w, h, true).also { scaled = it }
                    } else {
                        decoded
                    }
                    bmp.getPixels(pxBuf, 0, w, 0, 0, w, h)

                    var shiftX = 0
                    var shiftY = 0
                    var bestScale = 1f
                    if (config.alignFrames && !isAnchorFrame && anchorThumb != null) {
                        val candidateScales = if (config.compensateFocusBreathing) {
                            floatArrayOf(0.985f, 1.0f, 1.015f)
                        } else {
                            floatArrayOf(1.0f)
                        }
                        var bestErr = Float.MAX_VALUE
                        var bestDx = 0
                        var bestDy = 0
                        for (sc in candidateScales) {
                            val testBmp = if (sc == 1f) bmp else {
                                val sw = (w * sc).roundToInt().coerceAtLeast(32)
                                val sh = (h * sc).roundToInt().coerceAtLeast(32)
                                val scaled = Bitmap.createScaledBitmap(bmp, sw, sh, true)
                                try {
                                    if (sw >= w && sh >= h) {
                                        val cx = ((sw - w) / 2).coerceAtLeast(0)
                                        val cy = ((sh - h) / 2).coerceAtLeast(0)
                                        Bitmap.createBitmap(scaled, cx, cy, w, h)
                                    } else {
                                        val padded = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                        val canvas = android.graphics.Canvas(padded)
                                        canvas.drawBitmap(bmp, 0f, 0f, null)
                                        canvas.drawBitmap(scaled, (w - sw) / 2f, (h - sh) / 2f, null)
                                        padded
                                    }
                                } finally {
                                    if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
                                }
                            }
                            val thumb = try {
                                buildLumaThumb(testBmp, anchorThumbW, anchorThumbH)
                            } finally {
                                if (testBmp !== bmp && !testBmp.isRecycled) testBmp.recycle()
                            }
                            val (dxThumb, dyThumb, err) = estimateTranslationWithError(
                                anchorThumb, thumb, anchorThumbW, anchorThumbH
                            )
                            if (err < bestErr) {
                                bestErr = err
                                bestDx = dxThumb
                                bestDy = dyThumb
                                bestScale = sc
                            }
                        }
                        shiftX = (bestDx.toFloat() * w / anchorThumbW.toFloat()).roundToInt()
                            .coerceIn(-w / 14, w / 14)
                        shiftY = (bestDy.toFloat() * h / anchorThumbH.toFloat()).roundToInt()
                            .coerceIn(-h / 14, h / 14)
                        if (abs(shiftX) > maxAbsShiftX) maxAbsShiftX = abs(shiftX)
                        if (abs(shiftY) > maxAbsShiftY) maxAbsShiftY = abs(shiftY)
                    }
                    // If focus breathing scale differs, center-crop (>1f) or center-pad (<1f) into pxBuf
                    if (bestScale != 1f) {
                        val sw = (w * bestScale).roundToInt().coerceAtLeast(32)
                        val sh = (h * bestScale).roundToInt().coerceAtLeast(32)
                        val tmpScaled = Bitmap.createScaledBitmap(bmp, sw, sh, true)
                        try {
                            if (sw >= w && sh >= h) {
                                val cx = ((sw - w) / 2).coerceAtLeast(0)
                                val cy = ((sh - h) / 2).coerceAtLeast(0)
                                tmpScaled.getPixels(pxBuf, 0, w, cx, cy, w, h)
                            } else {
                                val padded = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                try {
                                    val canvas = android.graphics.Canvas(padded)
                                    canvas.drawBitmap(bmp, 0f, 0f, null)
                                    val px = ((w - sw) / 2f)
                                    val py = ((h - sh) / 2f)
                                    canvas.drawBitmap(tmpScaled, px, py, null)
                                    padded.getPixels(pxBuf, 0, w, 0, 0, w, h)
                                } finally {
                                    if (!padded.isRecycled) padded.recycle()
                                }
                            }
                        } finally {
                            if (tmpScaled !== bmp && !tmpScaled.isRecycled) tmpScaled.recycle()
                        }
                    }

                    val pyramidOk = if (!pyramidFailed && pyramidSession != null) {
                        runCatching {
                            pyramidSession!!.addFrame(pxBuf, shiftX, shiftY)
                            true
                        }.onFailure {
                            pyramidFailed = true
                            pyramidSession = null
                            PLog.w(TAG, "PyramidFocusStacker addFrame failed; falling back to accumulator", it)
                        }.getOrDefault(false)
                    } else false

                    val rustFused = if (pyramidOk) {
                        true
                    } else com.hinnka.mycamera.nativebridge.RustImageEngine.focusFusionAccumulate(
                        pixels = pxBuf,
                        width = w,
                        height = h,
                        shiftX = shiftX,
                        shiftY = shiftY,
                        accR = accR,
                        accG = accG,
                        accB = accB,
                        accW = accW,
                    )
                    if (!rustFused) {
                    // Fill luminance array
                    for (i in 0 until n) {
                        val c = pxBuf[i]
                        lumBuf[i] = 0.2126f * ((c shr 16) and 0xFF) +
                            0.7152f * ((c shr 8) and 0xFF) +
                            0.0722f * (c and 0xFF)
                    }

                    // Hybrid Laplacian + Sobel focus measure
                    for (y in 1 until h - 1) {
                        val yw = y * w
                        for (x in 1 until w - 1) {
                            val idx = yw + x
                            val lap = abs(
                                4f * lumBuf[idx] -
                                    lumBuf[idx - 1] -
                                    lumBuf[idx + 1] -
                                    lumBuf[idx - w] -
                                    lumBuf[idx + w]
                            )
                            val gx = abs(lumBuf[idx + 1] - lumBuf[idx - 1])
                            val gy = abs(lumBuf[idx + w] - lumBuf[idx - w])
                            val e = lap * 0.72f + (gx + gy) * 0.28f
                            // Raise to >2 power for crisp focus-plane selection without ringing
                            energyBuf[idx] = e * e * (1f + 0.015f * e) + 0.01f
                        }
                    }

                    // 3x3 box feather smoothing eliminates abrupt halo seams between planes
                    for (y in 1 until h - 1) {
                        val yw = y * w
                        for (x in 1 until w - 1) {
                            val idx = yw + x
                            smoothBuf[idx] = (
                                energyBuf[idx - w - 1] + energyBuf[idx - w] + energyBuf[idx - w + 1] +
                                    energyBuf[idx - 1] + energyBuf[idx] * 2f + energyBuf[idx + 1] +
                                    energyBuf[idx + w - 1] + energyBuf[idx + w] + energyBuf[idx + w + 1]
                                ) * 0.1f
                        }
                    }

                    // Accumulate aligned pixel RGB weighted by smoothed focus energy
                    for (y in 0 until h) {
                        val sy = (y - shiftY).coerceIn(0, h - 1)
                        val dstRow = y * w
                        val srcRow = sy * w
                        for (x in 0 until w) {
                            val sx = (x - shiftX).coerceIn(0, w - 1)
                            val dstIdx = dstRow + x
                            val srcIdx = srcRow + sx
                            val e = smoothBuf[srcIdx].takeIf { it > 0f } ?: 0.01f
                            // Squared winner-take-all energy weighting suppresses blurry background halos on sharp edges
                            val wt = (e * e).coerceAtLeast(0.001f)
                            val c = pxBuf[srcIdx]
                            accR[dstIdx] += ((c shr 16) and 0xFF) * wt
                            accG[dstIdx] += ((c shr 8) and 0xFF) * wt
                            accB[dstIdx] += (c and 0xFF) * wt
                            accW[dstIdx] += wt
                        }
                    }
                    }
                    if (!pyramidOk) fallbackCount++
                    usedCount++
                } finally {
                    scaled?.let { if (!it.isRecycled) it.recycle() }
                    if (!isAnchorFrame && !decoded.isRecycled) decoded.recycle()
                }
            }

            if (usedCount < 2) {
                return@withContext BlendResult(null, 0L, usedCount, "Could not decode enough frames")
            }

            val pyramidBmp = if (!pyramidFailed && pyramidSession != null && pyramidSession!!.count == usedCount) {
                runCatching { pyramidSession!!.finish() }
                    .onFailure { PLog.w(TAG, "PyramidFocusStacker finish failed; falling back", it) }
                    .getOrNull()
            } else null
            // Release multi-band pyramid arrays before border crop & JPEG compression.
            pyramidSession = null

            val fullBmp = if (pyramidBmp != null) {
                PLog.i(TAG, "Merged $usedCount frames via 4-level Laplacian Pyramid PMax stacker")
                pyramidBmp
            } else if (fallbackCount == usedCount && fallbackCount >= 2) {
                val outPx = IntArray(n)
                for (i in 0 until n) {
                    val inv = if (accW[i] > 0f) 1f / accW[i] else 0f
                    val r = (accR[i] * inv + 0.5f).toInt().coerceIn(0, 255)
                    val g = (accG[i] * inv + 0.5f).toInt().coerceIn(0, 255)
                    val b = (accB[i] * inv + 0.5f).toInt().coerceIn(0, 255)
                    outPx[i] = Color.argb(255, r, g, b)
                }
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(outPx, 0, w, 0, 0, w, h)
                }
            } else {
                return@withContext BlendResult(null, SystemClock.elapsedRealtime() - t0, usedCount, "Focus stacker ran out of memory")
            }
            outBmp = if (config.autoCropBorders && (maxAbsShiftX > 0 || maxAbsShiftY > 0)) {
                val cropX = maxAbsShiftX.coerceAtMost(w / 12)
                val cropY = maxAbsShiftY.coerceAtMost(h / 12)
                val cw = (w - cropX * 2).coerceAtLeast(w / 2)
                val ch = (h - cropY * 2).coerceAtLeast(h / 2)
                try {
                    Bitmap.createBitmap(fullBmp, cropX, cropY, cw, ch).also {
                        if (it !== fullBmp && !fullBmp.isRecycled) fullBmp.recycle()
                    }
                } catch (t: Throwable) {
                    if (!fullBmp.isRecycled) fullBmp.recycle()
                    throw t
                }
            } else {
                fullBmp
            }

            val uri = saveWithExif(context, outBmp, anchor.file, jpegQuality, prefix = "SCAM_FUSION")
            val heroUri = if (config.exportHeroPair && anchorBmp != null) {
                saveWithExif(context, anchorBmp, anchor.file, jpegQuality, prefix = "SCAM_HERO")
            } else null
            val elapsed = SystemClock.elapsedRealtime() - t0
            PLog.i(TAG, "Focus Fusion saved ($usedCount frames, ${outBmp.width}x${outBmp.height}) in ${elapsed}ms -> $uri (hero=$heroUri)")
            BlendResult(uri, elapsed, usedCount, if (uri == null) "Failed to write output photo" else null, heroUri)
        } catch (e: Throwable) {
            PLog.e(TAG, "Focus Fusion failed", e)
            BlendResult(null, SystemClock.elapsedRealtime() - t0, 0, e.message ?: "Blend failed")
        } finally {
            outBmp?.let { if (!it.isRecycled) it.recycle() }
            anchorBmp?.let { if (!it.isRecycled && it !== outBmp) it.recycle() }
            scratchRef?.let { releaseScratch(it) }
        }
    }

    private fun decodeOriented(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while (maxOf(rawW, rawH) / sample > maxEdge * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val longEdge = maxOf(bmp.width, bmp.height)
        if (longEdge > maxEdge) {
            val ratio = maxEdge.toFloat() / longEdge.toFloat()
            val nw = (bmp.width * ratio).roundToInt().coerceAtLeast(1)
            val nh = (bmp.height * ratio).roundToInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(bmp, nw, nh, true)
            if (resized !== bmp && !bmp.isRecycled) bmp.recycle()
            bmp = resized
        }
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                else -> return bmp
            }
        }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (rotated !== bmp && !bmp.isRecycled) bmp.recycle()
        return rotated
    }

    private fun buildLumaThumb(bmp: Bitmap, tw: Int, th: Int): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bmp, tw, th, true)
        val px = IntArray(tw * th)
        try {
            scaled.getPixels(px, 0, tw, 0, 0, tw, th)
        } finally {
            if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
        }
        return FloatArray(tw * th) { i ->
            val c = px[i]
            0.2126f * ((c shr 16) and 0xFF) +
                0.7152f * ((c shr 8) and 0xFF) +
                0.0722f * (c and 0xFF)
        }
    }

    private fun estimateTranslationWithError(
        ref: FloatArray,
        cur: FloatArray,
        w: Int,
        h: Int,
    ): Triple<Int, Int, Float> {
        var bestDx = 0
        var bestDy = 0
        var bestErr = Float.MAX_VALUE
        val margin = ALIGN_SEARCH_PX + 2
        if (w <= margin * 2 || h <= margin * 2) return Triple(0, 0, Float.MAX_VALUE)

        for (dy in -ALIGN_SEARCH_PX..ALIGN_SEARCH_PX) {
            for (dx in -ALIGN_SEARCH_PX..ALIGN_SEARCH_PX) {
                var err = 0f
                var samples = 0
                var y = margin
                while (y < h - margin) {
                    val refRow = y * w
                    val curRow = (y - dy) * w
                    var x = margin
                    while (x < w - margin) {
                        err += abs(ref[refRow + x] - cur[curRow + (x - dx)])
                        samples++
                        x += 2
                    }
                    y += 2
                }
                val avg = if (samples > 0) err / samples else Float.MAX_VALUE
                if (avg < bestErr) {
                    bestErr = avg
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return Triple(bestDx, bestDy, bestErr)
    }

    private fun saveWithExif(
        context: Context,
        bmp: Bitmap,
        anchorFile: File,
        jpegQuality: Int,
        prefix: String = "SCAM_FUSION",
    ): Uri? {
        val tmpFile = File.createTempFile("focus_fusion_out_", ".jpg", context.cacheDir)
        try {
            FileOutputStream(tmpFile).use { out ->
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(85, 100), out)) {
                    return null
                }
                out.flush()
            }
            // Copy key EXIF tags from anchor (orientation already baked into pixels)
            runCatching {
                val srcExif = ExifInterface(anchorFile.absolutePath)
                val dstExif = ExifInterface(tmpFile.absolutePath)
                val tags = listOf(
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_EXPOSURE_TIME,
                    ExifInterface.TAG_F_NUMBER,
                    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                    ExifInterface.TAG_FOCAL_LENGTH,
                    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                    ExifInterface.TAG_GPS_LATITUDE,
                    ExifInterface.TAG_GPS_LATITUDE_REF,
                    ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_GPS_LONGITUDE_REF,
                )
                tags.forEach { tag -> srcExif.getAttribute(tag)?.let { v -> dstExif.setAttribute(tag, v) } }
                dstExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                dstExif.saveAttributes()
            }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${prefix}_${stamp}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Scam_FocusFusion")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val ok = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    tmpFile.inputStream().use { inp -> inp.copyTo(out) }
                } != null
            }.getOrDefault(false)
            if (!ok) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                runCatching { resolver.update(uri, done, null, null) }
            }
            return uri
        } finally {
            runCatching { if (tmpFile.exists()) tmpFile.delete() }
        }
    }
}
