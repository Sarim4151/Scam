package com.hinnka.mycamera.processor

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.ml.DepthModel
import com.hinnka.mycamera.ml.RelativeDepthMap
import com.hinnka.mycamera.ml.RelativeDepthMapFile
import com.hinnka.mycamera.ml.SharedDepthEstimator
import com.hinnka.mycamera.ml.SharedPortraitMatteEstimator
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Handles the post-processing of the Depth Map for high-quality optical bokeh.
 * This class coordinates the GPU compute pipeline for edge refinement (Guided Filter)
 * and realistic bokeh convolution.
 */
class DepthBokehProcessor(context: Context) {
    companion object {
        private const val TAG = "DepthBokehProcessor"
        private const val PREFS_NAME = "scam_bokeh_grain_prefs"
        private const val KEY_GRAIN_MATCH = "grain_match_scale"

        private val _grainMatchScale = kotlinx.coroutines.flow.MutableStateFlow(1.0f)
        val grainMatchScale: kotlinx.coroutines.flow.StateFlow<Float> = _grainMatchScale

        @Volatile
        private var grainMatchLoaded = false

        fun ensureGrainMatchLoaded(context: Context) {
            if (grainMatchLoaded) return
            synchronized(this) {
                if (grainMatchLoaded) return
                val saved = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getFloat(KEY_GRAIN_MATCH, 1.0f)
                    .coerceIn(0f, 2.0f)
                _grainMatchScale.value = saved
                grainMatchLoaded = true
            }
        }

        fun setGrainMatchScale(context: Context, scale: Float) {
            val clamped = scale.coerceIn(0f, 2.0f)
            _grainMatchScale.value = clamped
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putFloat(KEY_GRAIN_MATCH, clamped)
                .apply()
        }
    }

    private val appContext = context.applicationContext
    private val processor = OglBokehProcessor()
    private val mutex = Mutex()

    /**
     * Applies optical-grade computational bokeh to the high-res image.
     *
     * @param originalImage The high resolution RGB image (e.g. 12MP).
     * @param focusX The horizontal focus coordinate, normalized to the image.
     * @param focusY The vertical focus coordinate, normalized to the image. Focus is selected
     * from the detected portrait or the depth map when either coordinate is missing.
     * @param aperture The simulated f-number. Lower values increase blur.
     * @param bokehStyle The optical point-spread profile used for defocused highlights.
     * @param depthModel The depth model or portrait segmentation selected for this photo.
     * @param guideImage The co-registered image used for depth and matte estimation.
     * @return The rendered bitmap, or the input if bokeh is disabled or unavailable.
     */
    suspend fun applyHighQualityBokeh(
        context: Context,
        photoId: String?,
        originalImage: Bitmap,
        focusX: Float?,
        focusY: Float?,
        aperture: Float,
        bokehStyle: BokehStyle = BokehStyle.NATURAL,
        depthModel: DepthModel = DepthModel.DEPTH_ANYTHING_V3,
        guideImage: Bitmap = originalImage,
    ): Bitmap = mutex.withLock {
        require(guideImage.width == originalImage.width && guideImage.height == originalImage.height)
        if (!aperture.isFinite() || aperture > 16.0f || aperture <= 0f) {
            return originalImage
        }
        if (depthModel !is DepthModel.Estimator) {
            return@withLock applyPortraitBokeh(originalImage, guideImage, aperture, bokehStyle)
        }

        val startedAt = SystemClock.elapsedRealtime()
        var depthMap: RelativeDepthMap? = null
        val floatDepthFile = photoId?.let {
            GalleryManager.getFloatDepthFile(context, it, depthModel).takeIf { file -> file.parentFile?.isDirectory == true }
        }
        if (floatDepthFile != null && floatDepthFile.exists()) {
            depthMap = try {
                RelativeDepthMapFile.read(floatDepthFile, depthModel.modelId)
            } catch (error: Exception) {
                // Another depth model's or format's cache: replace it with this model's depth.
                PLog.w(TAG, "Discarding depth cache: ${error.message}")
                floatDepthFile.delete()
                null
            }
        }

        val depthFromCache = depthMap != null
        if (depthMap == null) {
            depthMap = SharedDepthEstimator.estimateDepth(appContext, guideImage, depthModel)

            if (depthMap != null && floatDepthFile != null) {
                try {
                    RelativeDepthMapFile.write(floatDepthFile, depthMap, depthModel.modelId)
                } catch (error: Exception) {
                    PLog.w(TAG, "Unable to write floating-point depth cache", error)
                }
            }
        }

        val baseDepth = depthMap ?: return@withLock originalImage
        val depthReadyAt = SystemClock.elapsedRealtime()
        val detection = DepthBokehSubject.detectWithPrior(baseDepth)
        val matte = SharedPortraitMatteEstimator.estimateMask(appContext, guideImage, detection.coarsePrior)
        val portrait = matte?.let {
            val fallbackDisparity = (detection.range.minDisparity + detection.range.maxDisparity) * 0.5f
            PortraitBokehDepth.fromMatte(baseDepth, it, fallbackDisparity)
        }
        val renderStartedAt = SystemClock.elapsedRealtime()
        ensureGrainMatchLoaded(appContext)
        val grainSigma = if (_grainMatchScale.value <= 0f) 0f else (estimateFilmGrainSigma(guideImage) * _grainMatchScale.value).coerceAtMost(0.08f)
        val resolvedStyle = PortraitOpticsPostProcessor.resolveBokehStyle(bokehStyle)
        val result = processor.applyBokeh(
            originalImage,
            baseDepth,
            focusX,
            focusY,
            aperture,
            resolvedStyle,
            automaticSubject = detection.focusRange,
            portrait = portrait,
            restoreGrainSigma = grainSigma,
        )
        PortraitDepthSidecarStore.save(baseDepth, appContext)
        val processed = result?.let { PortraitOpticsPostProcessor.applyIfNeeded(it, baseDepth, appContext) }
        if (result != null && processed !== null && processed !== result && result !== originalImage && !result.isRecycled) {
            result.recycle()
        }
        val finishedAt = SystemClock.elapsedRealtime()
        PLog.d(TAG, "Lens blur pipeline: model=$depthModel depthCache=$depthFromCache " +
            "depth=${depthReadyAt - startedAt}ms subjectAndMatte=${renderStartedAt - depthReadyAt}ms " +
            "renderAndRelease=${finishedAt - renderStartedAt}ms total=${finishedAt - startedAt}ms")
        processed ?: originalImage
    }

    private suspend fun applyPortraitBokeh(
        originalImage: Bitmap,
        guideImage: Bitmap,
        aperture: Float,
        bokehStyle: BokehStyle,
    ): Bitmap {
        val startedAt = SystemClock.elapsedRealtime()
        val matte = SharedPortraitMatteEstimator.estimateMask(appContext, guideImage) ?: return originalImage
        val renderStartedAt = SystemClock.elapsedRealtime()
        ensureGrainMatchLoaded(appContext)
        val grainSigma = if (_grainMatchScale.value <= 0f) 0f else (estimateFilmGrainSigma(guideImage) * _grainMatchScale.value).coerceAtMost(0.08f)
        val result = processor.applyBokeh(
            originalImage,
            lowResDepthMap = null,
            focusX = null,
            focusY = null,
            aperture = aperture,
            bokehStyle = PortraitOpticsPostProcessor.resolveBokehStyle(bokehStyle),
            portrait = PortraitBokehDepth.fromSegmentation(matte),
            restoreGrainSigma = grainSigma,
        )
        PLog.d(TAG, "Lens blur pipeline: model=${DepthModel.PORTRAIT_MATTE} " +
            "portraitMatte=${renderStartedAt - startedAt}ms renderAndRelease=${SystemClock.elapsedRealtime() - renderStartedAt}ms")
        return result ?: originalImage
    }

    /**
     * Estimates high-frequency organic film grain sigma directly from the input photo using
     * Immerkaer's 4-neighbor Laplacian residual across 36 small flat midtone patches.
     * Engine-agnostic: works identically for Fotufilm, Spektrafilm, and all other 31 engines,
     * while returning 0f for clean non-grainy photos so smooth bokeh stays untouched.
     */
    private fun estimateFilmGrainSigma(bitmap: Bitmap): Float {
        if (bitmap.isRecycled || bitmap.config == Bitmap.Config.HARDWARE ||
            bitmap.width < 64 || bitmap.height < 64
        ) return 0f
        return runCatching {
            val w = bitmap.width
            val h = bitmap.height
            val patchSize = 12
            val grid = 6
            val patch = IntArray(patchSize * patchSize)
            val mads = ArrayList<Float>(grid * grid)
            for (gy in 0 until grid) {
                val py = ((gy + 0.5f) / grid * (h - patchSize)).toInt().coerceIn(0, h - patchSize)
                for (gx in 0 until grid) {
                    val px = ((gx + 0.5f) / grid * (w - patchSize)).toInt().coerceIn(0, w - patchSize)
                    bitmap.getPixels(patch, 0, patchSize, px, py, patchSize, patchSize)
                    var sumLap = 0f
                    var valid = 0
                    for (y in 1 until patchSize - 1) {
                        val rowOff = y * patchSize
                        for (x in 1 until patchSize - 1) {
                            val idx = rowOff + x
                            val c = patch[idx]
                            val cy = (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f
                            if (cy < 0.06f || cy > 0.94f) continue
                            val l = patch[idx - 1]
                            val r = patch[idx + 1]
                            val u = patch[idx - patchSize]
                            val d = patch[idx + patchSize]
                            val ly = (0.2126f * ((l shr 16) and 0xFF) + 0.7152f * ((l shr 8) and 0xFF) + 0.0722f * (l and 0xFF)) / 255f
                            val ry = (0.2126f * ((r shr 16) and 0xFF) + 0.7152f * ((r shr 8) and 0xFF) + 0.0722f * (r and 0xFF)) / 255f
                            val uy = (0.2126f * ((u shr 16) and 0xFF) + 0.7152f * ((u shr 8) and 0xFF) + 0.0722f * (u and 0xFF)) / 255f
                            val dy = (0.2126f * ((d shr 16) and 0xFF) + 0.7152f * ((d shr 8) and 0xFF) + 0.0722f * (d and 0xFF)) / 255f
                            // Divide by sqrt(20) ≈ 4.472 for unit-variance Gaussian normalization
                            sumLap += kotlin.math.abs(4f * cy - ly - ry - uy - dy) / 4.4721f
                            valid++
                        }
                    }
                    if (valid >= 32) mads.add(sumLap / valid)
                }
            }
            if (mads.size < 4) return@runCatching 0f
            mads.sort()
            // 25th percentile isolates the flattest midtone areas so edges/hair never inflate the estimate
            val q25 = mads[(mads.size / 4).coerceIn(0, mads.lastIndex)]
            val sigma = q25 * 1.2533f
            if (sigma < 0.0085f) 0f else sigma.coerceAtMost(0.06f)
        }.getOrDefault(0f)
    }

    fun close() = Unit
}
