package com.hinnka.mycamera.nativebridge

import com.hinnka.mycamera.utils.PLog

/**
 * JNI bridge for the native Rust imaging core (`libscam_core_rs.so`, arm64-v8a).
 * Gracefully reports [isAvailable] = false if the native library is absent so callers
 * can fall back to the pure-Kotlin implementation with zero crash risk.
 */
object RustImageEngine {
    private const val TAG = "RustImageEngine"

    val isAvailable: Boolean = runCatching {
        System.loadLibrary("scam_core_rs")
        true
    }.onFailure {
        PLog.w(TAG, "libscam_core_rs.so unavailable, using Kotlin fallback: ${it.message}")
    }.getOrDefault(false)

    @JvmStatic
    private external fun nativeEngineInfo(): String?

    /** Returns a short human-readable summary of active Rust/NEON native acceleration. */
    fun engineInfoSummary(): String {
        if (!isAvailable) return "Kotlin fallback · GLSL ES 3.1 compute ready"
        val core = runCatching { nativeEngineInfo() }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "scam_core_rs · active"
        return "$core · GLSL ES 3.1 compute ready"
    }

    @JvmStatic
    private external fun nativeLaplacianSharpness(pixels: IntArray, width: Int, height: Int): Float

    @JvmStatic
    private external fun nativeAdaptiveTextContrastRescue(
        pixels: IntArray,
        width: Int,
        height: Int,
        strength: Float,
    ): Int

    fun laplacianSharpness(pixels: IntArray, width: Int, height: Int): Float? {
        if (!isAvailable || pixels.isEmpty() || width < 3 || height < 3) return null
        return runCatching { nativeLaplacianSharpness(pixels, width, height) }.getOrNull()
    }

    /** Mutates [pixels] in-place with dual-scale f32 edge-gated text-contrast rescue. */
    fun adaptiveTextContrastRescueInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        strength: Float,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 5 || height < 5 || !strength.isFinite() || strength <= 0.01f) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeAdaptiveTextContrastRescue(pixels, width, height, strength) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeFocusFusionAccumulate(
        pixels: IntArray,
        width: Int,
        height: Int,
        shiftX: Int,
        shiftY: Int,
        accR: FloatArray,
        accG: FloatArray,
        accB: FloatArray,
        accW: FloatArray,
    ): Int

    /**
     * Step 2: Multi-threaded (`rayon`) Focus Fusion pass across all CPU cores.
     * Returns true when Rust completed the pass, false to trigger Kotlin fallback.
     */
    fun focusFusionAccumulate(
        pixels: IntArray,
        width: Int,
        height: Int,
        shiftX: Int,
        shiftY: Int,
        accR: FloatArray,
        accG: FloatArray,
        accB: FloatArray,
        accW: FloatArray,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 3 || height < 3) return false
        return runCatching {
            nativeFocusFusionAccumulate(pixels, width, height, shiftX, shiftY, accR, accG, accB, accW) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeAlignTranslationSad(
        refPixels: IntArray,
        candPixels: IntArray,
        width: Int,
        height: Int,
        maxShift: Int,
    ): Long

    @JvmStatic
    private external fun nativeRobustBurstMerge(
        refPixels: IntArray,
        candPixels: IntArray,
        width: Int,
        height: Int,
        shiftX: Int,
        shiftY: Int,
        huberDelta: Float,
        accR: FloatArray,
        accG: FloatArray,
        accB: FloatArray,
        accW: FloatArray,
    ): Int

    /**
     * Step 3a: Parallel coarse-to-fine SAD translation aligner (`rayon`).
     * Returns `Pair(shiftX, shiftY)` or `null` if native Rust core is unavailable.
     */
    fun alignTranslationSad(
        refPixels: IntArray,
        candPixels: IntArray,
        width: Int,
        height: Int,
        maxShift: Int = 32,
    ): Pair<Int, Int>? {
        if (!isAvailable || refPixels.isEmpty() || candPixels.isEmpty() || width < 16 || height < 16) return null
        return runCatching {
            val packed = nativeAlignTranslationSad(refPixels, candPixels, width, height, maxShift)
            val dx = (packed shr 32).toInt()
            val dy = packed.toInt()
            dx to dy
        }.getOrNull()
    }

    /**
     * Step 3b: Parallel Huber / ghost-rejecting frame accumulator (`rayon`).
     * Returns true when Rust completed the merge, false to trigger Kotlin fallback.
     */
    fun robustBurstMerge(
        refPixels: IntArray,
        candPixels: IntArray,
        width: Int,
        height: Int,
        shiftX: Int,
        shiftY: Int,
        huberDelta: Float = 18f,
        accR: FloatArray,
        accG: FloatArray,
        accB: FloatArray,
        accW: FloatArray,
    ): Boolean {
        if (!isAvailable || refPixels.isEmpty() || candPixels.isEmpty() || width < 2 || height < 2) return false
        return runCatching {
            nativeRobustBurstMerge(refPixels, candPixels, width, height, shiftX, shiftY, huberDelta, accR, accG, accB, accW) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeClaheLuminance(
        pixels: IntArray,
        width: Int,
        height: Int,
        gridSize: Int,
        clipLimit: Float,
        blendStrength: Float,
    ): Int

    /**
     * Step 4: Parallel tiled CLAHE luminance local-contrast rescue (`rayon`) with bilinear CDF
     * interpolation (zero block seams, hue-preserving). Mutates [pixels] in-place.
     */
    fun claheLuminanceInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        gridSize: Int = 8,
        clipLimit: Float = 2.0f,
        blendStrength: Float = 0.35f,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 16 || height < 16 || !blendStrength.isFinite() || blendStrength <= 0.01f) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeClaheLuminance(pixels, width, height, gridSize, clipLimit, blendStrength) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeHighPassFilterI16(
        samples: ShortArray,
        sampleRate: Int,
        cutoffHz: Float,
        prevXBits: Int,
        prevYBits: Int,
    ): Long

    @JvmStatic
    private external fun nativeRemoveHotPixelsAndCleanChroma(
        pixels: IntArray,
        width: Int,
        height: Int,
        hotThreshold: Float,
    ): Int

    /**
     * Step 5: Stateful 1st-order high-pass audio filter with soft `tanh` limiter.
     * Returns updated `Pair(prevX, prevY)` or `null` if Rust core is unavailable.
     */
    fun highPassFilterI16InPlace(
        samples: ShortArray,
        sampleRate: Int,
        cutoffHz: Float,
        prevX: Float,
        prevY: Float,
    ): Pair<Float, Float>? {
        if (!isAvailable || samples.isEmpty() || sampleRate <= 0 || cutoffHz <= 1f) return null
        return runCatching {
            val packed = nativeHighPassFilterI16(samples, sampleRate, cutoffHz, prevX.toRawBits(), prevY.toRawBits())
            Float.fromBits((packed shr 32).toInt()) to Float.fromBits(packed.toInt())
        }.getOrNull()
    }

    /**
     * Step 6: Parallel isolated hot-pixel suppressor & gentle chroma speckle cleanup (`rayon`).
     * Mutates [pixels] in-place while preserving true stars and sharp edges.
     */
    fun removeHotPixelsAndCleanChromaInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        hotThreshold: Float = 42f,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 3 || height < 3) return false
        return runCatching {
            nativeRemoveHotPixelsAndCleanChroma(pixels, width, height, hotThreshold) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeTiledL1AlignMerge(
        refPixels: IntArray,
        candPixels: IntArray,
        width: Int,
        height: Int,
        tileSize: Int,
        searchRadius: Int,
        noiseSigma: Float,
        accR: FloatArray,
        accG: FloatArray,
        accB: FloatArray,
        accW: FloatArray,
    ): Int

    /**
     * HDR+ / Sabre-inspired overlapping-tile L1 alignment & Wiener confidence temporal merge.
     * Runs across all CPU cores with ARM64 NEON luminance extraction.
     */
    fun tiledL1AlignMerge(
        refPixels: IntArray,
        candPixels: IntArray,
        width: Int,
        height: Int,
        tileSize: Int = 32,
        searchRadius: Int = 8,
        noiseSigma: Float = 16f,
        accR: FloatArray,
        accG: FloatArray,
        accB: FloatArray,
        accW: FloatArray,
    ): Boolean {
        if (!isAvailable || refPixels.isEmpty() || candPixels.isEmpty() || width < 16 || height < 16) return false
        return runCatching {
            nativeTiledL1AlignMerge(refPixels, candPixels, width, height, tileSize, searchRadius, noiseSigma, accR, accG, accB, accW) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeTemporalMedianMerge(
        framesFlat: IntArray,
        frameCount: Int,
        width: Int,
        height: Int,
        ghostThreshold: Float,
        outPixels: IntArray,
    ): Int

    @JvmStatic
    private external fun nativeMotionDeblur(
        pixels: IntArray,
        width: Int,
        height: Int,
        strength: Float,
    ): Int

    /**
     * Snap Camera HDR-inspired parallel temporal median merge with per-pixel ghost rejection.
     * Eliminates hot pixels, chroma blotches, and passing objects across aligned ARGB frames.
     */
    fun temporalMedianMerge(
        frames: List<IntArray>,
        width: Int,
        height: Int,
        ghostThreshold: Float = 36f,
    ): IntArray? {
        if (!isAvailable || frames.size < 2 || width < 2 || height < 2) return null
        val fc = frames.size.coerceAtMost(16)
        val nLong = width.toLong() * height.toLong()
        if (nLong <= 0L || nLong > (16_000_000L * 4L) / fc) return null
        val n = nLong.toInt()
        if (frames.take(fc).any { it.size < n }) return null
        return runCatching {
            val flat = IntArray(n * fc)
            for (i in 0 until fc) {
                System.arraycopy(frames[i], 0, flat, i * n, n)
            }
            val out = IntArray(n)
            if (nativeTemporalMedianMerge(flat, fc, width, height, ghostThreshold, out) == 1) out else null
        }.getOrNull()
    }

    /**
     * GCam-inspired lightweight edge-gated luminance motion deblur (`rayon`).
     * Mutates [pixels] in-place while protecting deep shadows and clamping bright lamp halos.
     */
    fun motionDeblurInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        strength: Float = 0.45f,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 3 || height < 3 || !strength.isFinite() || strength <= 0.01f) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeMotionDeblur(pixels, width, height, strength) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeExposureFusionHdr(
        framesFlat: IntArray,
        frameCount: Int,
        width: Int,
        height: Int,
        outPixels: IntArray,
    ): Int

    /**
     * Snap Camera HDR-inspired Mertens exposure fusion across 2–5 bracketed ARGB frames (`rayon`).
     * Works on any Android device without RAW support.
     */
    fun exposureFusionHdr(
        frames: List<IntArray>,
        width: Int,
        height: Int,
    ): IntArray? {
        if (!isAvailable || frames.size < 2 || width < 3 || height < 3) return null
        val fc = frames.size.coerceAtMost(5)
        val nLong = width.toLong() * height.toLong()
        if (nLong <= 0L || nLong > (16_000_000L * 4L) / fc) return null
        val n = nLong.toInt()
        if (frames.take(fc).any { it.size < n }) return null
        return runCatching {
            val flat = IntArray(n * fc)
            for (i in 0 until fc) {
                System.arraycopy(frames[i], 0, flat, i * n, n)
            }
            val out = IntArray(n)
            if (nativeExposureFusionHdr(flat, fc, width, height, out) == 1) out else null
        }.getOrNull()
    }

    @JvmStatic
    private external fun nativeNightToneLift(
        pixels: IntArray,
        width: Int,
        height: Int,
        lut: IntArray,
    ): Int

    /**
     * Parallel Rust (`rayon`) Night Sight LUT tone-lift + dark reddish-brown noise floor cleanup.
     */
    fun nightToneLiftInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        lut: IntArray,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 2 || height < 2 || lut.size < 256) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeNightToneLift(pixels, width, height, lut) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeNightToneLiftAndSkin(
        pixels: IntArray,
        width: Int,
        height: Int,
        lut: IntArray,
        skinRestore: Int,
    ): Int

    /**
     * Fused parallel Rust (`rayon`) Night Sight LUT tone-lift + noise-floor cleanup + optional skin-safe balance.
     */
    fun nightToneLiftAndSkinInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        lut: IntArray,
        skinRestore: Boolean,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 2 || height < 2 || lut.size < 256) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeNightToneLiftAndSkin(pixels, width, height, lut, if (skinRestore) 1 else 0) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeApplyAiDeltaTransfer(
        fullPixels: IntArray,
        fullWidth: Int,
        fullHeight: Int,
        origSmall: IntArray,
        enhSmall: IntArray,
        smallWidth: Int,
        smallHeight: Int,
    ): Int

    /** Parallel Rust (`rayon`) full-res AI delta transfer without downsampling native megapixels. */
    fun applyAiDeltaTransferInPlace(
        fullPixels: IntArray,
        fullWidth: Int,
        fullHeight: Int,
        origSmall: IntArray,
        enhSmall: IntArray,
        smallWidth: Int,
        smallHeight: Int,
    ): Boolean {
        if (!isAvailable || fullWidth < 1 || fullHeight < 1 || smallWidth < 1 || smallHeight < 1) return false
        val lenF = fullWidth.toLong() * fullHeight.toLong()
        val lenS = smallWidth.toLong() * smallHeight.toLong()
        if (fullPixels.size.toLong() < lenF || origSmall.size.toLong() < lenS || enhSmall.size.toLong() < lenS) return false
        return runCatching {
            nativeApplyAiDeltaTransfer(fullPixels, fullWidth, fullHeight, origSmall, enhSmall, smallWidth, smallHeight) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeNightSightFused(
        pixels: IntArray,
        width: Int,
        height: Int,
        lut: IntArray,
        skinRestore: Int,
        hotThreshold: Float,
        claheBlend: Float,
        claheClip: Float,
    ): Int

    /**
     * Single-copy fused Night Sight Rust (`rayon`) pass:
     * tone lift + shadow tint cleanup + optional skin balance + hot-pixel/chroma cleanup + CLAHE.
     */
    fun nightSightFusedInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        lut: IntArray,
        skinRestore: Boolean,
        hotThreshold: Float,
        claheBlend: Float,
        claheClip: Float,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 16 || height < 16 || lut.size < 256) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeNightSightFused(
                pixels, width, height, lut,
                if (skinRestore) 1 else 0,
                hotThreshold, claheBlend, claheClip,
            ) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeSnapHdrEdit(
        pixels: IntArray,
        width: Int,
        height: Int,
        shadows: Float,
        highlights: Float,
        warmth: Float,
        vignette: Float,
    ): Int

    /** Parallel Rust (`rayon`) Snap-style HDR editor tone pass: Shadows, Highlights, Warmth, Vignette. */
    fun snapHdrEditInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        shadows: Float,
        highlights: Float,
        warmth: Float,
        vignette: Float,
    ): Boolean {
        if (!isAvailable || pixels.isEmpty() || width < 2 || height < 2) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        return runCatching {
            nativeSnapHdrEdit(pixels, width, height, shadows, highlights, warmth, vignette) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativePyramidFocusStack(
        flatFrames: IntArray,
        frameCount: Int,
        width: Int,
        height: Int,
        outPixels: IntArray,
    ): Int

    /**
     * Parallel Rust (`rayon`) 4-level Laplacian Pyramid PMax focus stacker.
     * Takes `frameCount` aligned ARGB frames concatenated in [flatFrames].
     */
    fun pyramidFocusStack(
        flatFrames: IntArray,
        frameCount: Int,
        width: Int,
        height: Int,
    ): IntArray? {
        if (!isAvailable || frameCount !in 2..15 || width < 16 || height < 16) return null
        val nLong = width.toLong() * height.toLong()
        if (nLong <= 0L || nLong > 16_800_000L) return null
        val total = nLong * frameCount.toLong()
        if (total > 64_000_000L || flatFrames.size.toLong() < total) return null
        return runCatching {
            val out = IntArray(nLong.toInt())
            if (nativePyramidFocusStack(flatFrames, frameCount, width, height, out) == 1) out else null
        }.getOrNull()
    }

    @JvmStatic
    private external fun nativeNightPostProcessLinearRgb(
        rgb: FloatArray,
        width: Int,
        height: Int,
        doHotPixel: Int,
        doLightPollution: Int,
        doWiener: Int,
        doPsfDeconv: Int,
    ): Int

    /**
     * Fused parallel Rust (`rayon`) Night Sight linear-RGB post-process:
     * hot-pixel/dark-current clean + light-pollution subtract + Wiener sky denoise + PSF star deconv.
     */
    fun nightPostProcessLinearRgbInPlace(
        rgb: FloatArray,
        width: Int,
        height: Int,
        hotPixelClean: Boolean,
        lightPollutionReject: Boolean,
        wienerDenoise: Boolean,
        psfDeconv: Boolean,
    ): Boolean {
        if (!isAvailable || width < 4 || height < 4) return false
        if (rgb.size.toLong() < width.toLong() * height.toLong() * 3L) return false
        if (!hotPixelClean && !lightPollutionReject && !wienerDenoise && !psfDeconv) return true
        return runCatching {
            nativeNightPostProcessLinearRgb(
                rgb,
                width,
                height,
                if (hotPixelClean) 1 else 0,
                if (lightPollutionReject) 1 else 0,
                if (wienerDenoise) 1 else 0,
                if (psfDeconv) 1 else 0,
            ) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeComputeLumaHistogram256(
        pixels: IntArray,
        width: Int,
        height: Int,
        strideStep: Int,
        outBins: IntArray,
    ): Int

    fun computeLumaHistogram256(
        pixels: IntArray,
        width: Int,
        height: Int,
        strideStep: Int = 1,
        outBins: IntArray = IntArray(256),
    ): IntArray? {
        if (!isAvailable || width <= 0 || height <= 0 || outBins.size < 256) return null
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return null
        return runCatching {
            if (nativeComputeLumaHistogram256(pixels, width, height, strideStep.coerceAtLeast(1), outBins) == 1) outBins else null
        }.getOrNull()
    }

    @JvmStatic
    private external fun nativeProColorGradeArgb(
        pixels: IntArray,
        count: Int,
        params: FloatArray,
        slices: FloatArray,
    ): Int

    fun proColorGradeArgbInPlace(
        pixels: IntArray,
        count: Int,
        params: FloatArray,
        slices: FloatArray,
    ): Boolean {
        if (!isAvailable || count <= 0 || pixels.size < count || params.size < 20 || slices.size < 18) return false
        return runCatching {
            nativeProColorGradeArgb(pixels, count, params, slices) == 1
        }.getOrDefault(false)
    }

    @JvmStatic
    private external fun nativeBoxBlurFloat(
        src: FloatArray,
        dst: FloatArray,
        width: Int,
        height: Int,
        radius: Int,
    ): Int

    fun boxBlurFloat(src: FloatArray, width: Int, height: Int, radius: Int): FloatArray? {
        if (!isAvailable || width <= 0 || height <= 0) return null
        val n = width.toLong() * height.toLong()
        if (n <= 0L || src.size.toLong() < n) return null
        return runCatching {
            val dst = FloatArray(n.toInt())
            if (nativeBoxBlurFloat(src, dst, width, height, radius.coerceIn(1, 20)) == 1) dst else null
        }.getOrNull()
    }

    @JvmStatic
    private external fun nativePortraitOpticsPass(
        pixels: IntArray,
        width: Int,
        height: Int,
        depthVals: FloatArray,
        dWidth: Int,
        dHeight: Int,
        params: FloatArray,
    ): Int

    fun portraitOpticsPassInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        depthVals: FloatArray,
        dWidth: Int,
        dHeight: Int,
        params: FloatArray,
    ): Boolean {
        if (!isAvailable || width <= 0 || height <= 0 || dWidth <= 0 || dHeight <= 0 || params.size < 14) return false
        if (pixels.size.toLong() < width.toLong() * height.toLong()) return false
        if (depthVals.size.toLong() < dWidth.toLong() * dHeight.toLong()) return false
        return runCatching {
            nativePortraitOpticsPass(pixels, width, height, depthVals, dWidth, dHeight, params) == 1
        }.getOrDefault(false)
    }
}
