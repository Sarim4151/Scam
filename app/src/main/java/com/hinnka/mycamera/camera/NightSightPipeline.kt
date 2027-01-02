package com.hinnka.mycamera.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Night Sight-grade & Astro pipeline:
 * - Gyro angular speed smoothing over ~1.46s to distinguish handheld vs tripod-still
 * - First-frame shutter-shake drop + sharpest reference selection (Laplacian variance)
 * - Motion-mismatch anti-ghosting & Astro outlier/hot-pixel rejection + optional dark-frame subtraction
 * - Night AWB tint clamping, true-night tone curve (preserves dark skies & protects streetlights)
 * - Optional Red Night UI state for Astro dark adaptation.
 */
class NightSightPipeline(context: Context) : SensorEventListener {
    data class MotionState(
        val smoothedRadPerSec: Float = 0f,
        val isTripodStill: Boolean = false,
    )

    data class AstroConfig(
        val enabled: Boolean = false,
        val darkFrameSubtraction: Boolean = false,
        val redNightUi: Boolean = false,
    )

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val samples = ArrayDeque<Pair<Long, Float>>()

    private val _motionState = MutableStateFlow(MotionState())
    val motionState: StateFlow<MotionState> = _motionState.asStateFlow()

    private val _astroConfig = MutableStateFlow(AstroConfig())
    val astroConfig: StateFlow<AstroConfig> = _astroConfig.asStateFlow()

    @Volatile
    private var isMonitoring = false

    @Synchronized
    fun startGyroMonitoring() {
        if (isMonitoring) return
        isMonitoring = true
        runCatching {
            gyroSensor?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    @Synchronized
    fun stopGyroMonitoring() {
        if (!isMonitoring) return
        isMonitoring = false
        runCatching { sensorManager?.unregisterListener(this) }
        synchronized(samples) {
            samples.clear()
        }
        _motionState.value = MotionState()
    }

    fun updateAstroConfig(transform: (AstroConfig) -> AstroConfig) {
        _astroConfig.value = transform(_astroConfig.value)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val vx = event.values.getOrNull(0)?.takeIf { it.isFinite() } ?: return
        val vy = event.values.getOrNull(1)?.takeIf { it.isFinite() } ?: return
        val vz = event.values.getOrNull(2)?.takeIf { it.isFinite() } ?: return
        val omega = sqrt(vx * vx + vy * vy + vz * vz)
        if (!omega.isFinite()) return
        val nowNs = event.timestamp
        synchronized(samples) {
            if (!isMonitoring) return
            samples.addLast(nowNs to omega)
            val cutoffNs = nowNs - GYRO_WINDOW_NS
            while (samples.isNotEmpty() && samples.first.first < cutoffNs) {
                samples.removeFirst()
            }
            val avg = if (samples.isNotEmpty()) {
                var sum = 0f
                for (entry in samples) sum += entry.second
                sum / samples.size
            } else {
                0f
            }
            _motionState.value = MotionState(
                smoothedRadPerSec = avg,
                isTripodStill = samples.size >= 8 && avg < TRIPOD_STILL_THRESHOLD_RAD_S,
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /**
     * Drops the first frame when >= 3 frames exist (removes shutter-press shake), then picks
     * the frame with the highest Laplacian edge sharpness variance as the alignment reference.
     */
    fun selectSharpestReferenceIndex(
        lumaFrames: List<FloatArray>,
        width: Int,
        height: Int,
    ): Int {
        if (lumaFrames.size <= 1) return 0
        val startIdx = if (lumaFrames.size >= 3) 1 else 0
        var bestIdx = startIdx
        var bestScore = -1f
        for (i in startIdx until lumaFrames.size) {
            val score = laplacianSharpnessScore(lumaFrames[i], width, height)
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        return bestIdx
    }

    /**
     * Merges a linear RGB stack with motion-mismatch weighting for Night Sight, or sigma-clipped
     * outlier rejection (hot pixels / airplane streaks) + optional dark-frame subtraction for Astro.
     */
    fun mergeNightOrAstroStack(
        frames: List<FloatArray>,
        width: Int,
        height: Int,
        darkFrame: FloatArray? = null,
        isAstro: Boolean = false,
        noiseVariance: Float = 0.0005f,
    ): FloatArray {
        require(frames.isNotEmpty()) { "Night stack cannot be empty" }
        require(width > 0 && height > 0) { "Invalid frame dimensions: ${width}x$height" }
        val sizeLong = width.toLong() * height.toLong() * 3L
        require(sizeLong in 1L..Int.MAX_VALUE.toLong()) { "Frame buffer size overflow" }
        val size = sizeLong.toInt()
        require(frames.all { it.size >= size }) { "Frame smaller than expected $size floats" }
        val useDark = darkFrame != null && darkFrame.size >= size
        val ref = frames[0]
        if (frames.size == 1) {
            return if (useDark) FloatArray(size) { i -> max(0f, ref[i] - darkFrame!![i]) } else ref.copyOf()
        }

        val safeVar = noiseVariance.takeIf { it.isFinite() }?.coerceAtLeast(1e-7f) ?: 0.0005f
        val astroThreshold = ASTRO_OUTLIER_SIGMA * sqrt(safeVar)
        val out = FloatArray(size)
        for (i in 0 until size) {
            val rawBase = if (useDark) max(0f, ref[i] - darkFrame!![i]) else ref[i]
            val baseVal = if (rawBase.isFinite()) rawBase else 0f
            var sum = baseVal
            var wSum = 1f
            for (fIdx in 1 until frames.size) {
                val rawCand = if (useDark) max(0f, frames[fIdx][i] - darkFrame!![i]) else frames[fIdx][i]
                if (!rawCand.isFinite()) continue
                val diff = rawCand - baseVal
                if (isAstro && abs(diff) > astroThreshold) {
                    // Reject hot pixels & airplane streaks
                    continue
                }
                val w = exp(-(diff * diff) / (6f * safeVar)).coerceIn(0f, 1f)
                sum += rawCand * w
                wSum += w
            }
            out[i] = sum / max(wSum, 1e-6f)
        }
        return out
    }

    /**
     * Sabre-inspired overlapping-tile L1 burst align & Wiener confidence merge powered by
     * parallel ARM64 NEON Rust (`scam_core_rs`). Falls back safely to returning `frames[0]`.
     */
    fun mergeAlignedArgbBurstRust(
        frames: List<IntArray>,
        width: Int,
        height: Int,
        tileSize: Int = 32,
        searchRadius: Int = 8,
        noiseSigma: Float = 16f,
    ): IntArray {
        if (frames.isEmpty() || width < 16 || height < 16) return frames.firstOrNull() ?: IntArray(0)
        val nLong = width.toLong() * height.toLong()
        if (nLong <= 0L || nLong > 12_000_000L) return frames[0]
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return frames[0]
        val n = nLong.toInt()
        if (frames.size == 1 || frames[0].size < n) return frames[0]
        val ref = frames[0]
        val accR = FloatArray(n) { ((ref[it] shr 16) and 0xFF).toFloat() }
        val accG = FloatArray(n) { ((ref[it] shr 8) and 0xFF).toFloat() }
        val accB = FloatArray(n) { (ref[it] and 0xFF).toFloat() }
        val accW = FloatArray(n) { 1f }
        var mergedAny = false
        for (i in 1 until frames.size) {
            val cand = frames[i]
            if (cand.size < n) continue
            val ok = com.hinnka.mycamera.nativebridge.RustImageEngine.tiledL1AlignMerge(
                refPixels = ref,
                candPixels = cand,
                width = width,
                height = height,
                tileSize = tileSize,
                searchRadius = searchRadius,
                noiseSigma = noiseSigma,
                accR = accR,
                accG = accG,
                accB = accB,
                accW = accW,
            )
            if (ok) mergedAny = true
        }
        if (!mergedAny) return ref
        return IntArray(n) { idx ->
            val inv = 1f / accW[idx].coerceAtLeast(1e-4f)
            val r = (accR[idx] * inv).toInt().coerceIn(0, 255)
            val g = (accG[idx] * inv).toInt().coerceIn(0, 255)
            val b = (accB[idx] * inv).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    /**
     * Snap Camera HDR `nativeProcessLowlightmedian`-inspired temporal median burst merge in Rust.
     * Drops hot pixels, chroma blotches, and passing objects across aligned ARGB frames.
     */
    fun mergeTemporalMedianArgbBurstRust(
        frames: List<IntArray>,
        width: Int,
        height: Int,
        ghostThreshold: Float = 36f,
    ): IntArray {
        if (frames.isEmpty() || width < 2 || height < 2) return frames.firstOrNull() ?: IntArray(0)
        val nLong = width.toLong() * height.toLong()
        if (nLong <= 0L || nLong > 12_000_000L) return frames[0]
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) return frames[0]
        if (frames.size == 1) return frames[0]
        return com.hinnka.mycamera.nativebridge.RustImageEngine.temporalMedianMerge(
            frames = frames,
            width = width,
            height = height,
            ghostThreshold = ghostThreshold,
        ) ?: mergeAlignedArgbBurstRust(frames, width, height)
    }

    /** Clamps extreme orange/green AWB tint swings in very low light while keeping natural mood. */
    fun clampNightAwbGains(rGain: Float, gGain: Float, bGain: Float): FloatArray {
        val g = max(gGain, 1e-4f)
        val rRatio = (rGain / g).coerceIn(1.15f, 2.35f)
        val bRatio = (bGain / g).coerceIn(1.15f, 2.45f)
        return floatArrayOf(rRatio * g, g, bRatio * g)
    }

    /** True-Night linear tone mapping: keeps night skies dark, boosts midtone chroma, protects lamps. */
    fun applyTrueNightTone(linearRgb: FloatArray): FloatArray {
        val out = FloatArray(linearRgb.size)
        var i = 0
        while (i + 2 < linearRgb.size) {
            val r = max(0f, linearRgb[i])
            val g = max(0f, linearRgb[i + 1])
            val b = max(0f, linearRgb[i + 2])
            val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
            // Keep deep shadows anchored (no washed-out grey night sky) + protect bright lamps
            val shadowAnchor = if (y < 0.04f) y * 0.88f else y
            val lampCompress = shadowAnchor / (1f + 0.35f * max(0f, shadowAnchor - 0.65f))
            val scale = if (y > 1e-5f) lampCompress / y else 1f
            val sr = r * scale
            val sg = g * scale
            val sb = b * scale
            // Gentle midtone chroma lift
            val ny = 0.2126f * sr + 0.7152f * sg + 0.0722f * sb
            val chromaLift = if (ny in 0.08f..0.60f) 1.08f else 1.0f
            out[i] = max(0f, ny + (sr - ny) * chromaLift)
            out[i + 1] = max(0f, ny + (sg - ny) * chromaLift)
            out[i + 2] = max(0f, ny + (sb - ny) * chromaLift)
            i += 3
        }
        return out
    }

    /**
     * Fast chroma-first spatial denoising for universal low-light output:
     * suppresses rainbow shadow blotches while leaving luminance edges/stars crisp.
     */
    fun applyFastChromaDenoise(
        linearRgb: FloatArray,
        width: Int,
        height: Int,
        strength: Float = 0.72f,
    ): FloatArray {
        val s = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: return linearRgb
        val sizeLong = width.toLong() * height.toLong() * 3L
        if (s <= 0.01f || width < 3 || height < 3 || sizeLong !in 1L..Int.MAX_VALUE.toLong() || linearRgb.size.toLong() < sizeLong) {
            return linearRgb
        }
        val out = linearRgb.copyOf()
        val radius = 1
        for (y in radius until height - radius) {
            for (x in radius until width - radius) {
                val cIdx = (y * width + x) * 3
                val cr0 = linearRgb[cIdx]
                val cg0 = linearRgb[cIdx + 1]
                val cb0 = linearRgb[cIdx + 2]
                val y0 = 0.2126f * cr0 + 0.7152f * cg0 + 0.0722f * cb0
                val u0 = cr0 - y0
                val v0 = cb0 - y0
                var sumU = u0 * 2f
                var sumV = v0 * 2f
                var wSum = 2f
                for (dy in -radius..radius) {
                    for (dx in -radius..radius) {
                        if (dx == 0 && dy == 0) continue
                        val nIdx = ((y + dy) * width + (x + dx)) * 3
                        val nr = linearRgb[nIdx]
                        val ng = linearRgb[nIdx + 1]
                        val nb = linearRgb[nIdx + 2]
                        if (!nr.isFinite() || !ng.isFinite() || !nb.isFinite()) continue
                        val ny = 0.2126f * nr + 0.7152f * ng + 0.0722f * nb
                        val dl = ny - y0
                        val w = exp(-(dl * dl) / 0.004f)
                        sumU += (nr - ny) * w
                        sumV += (nb - ny) * w
                        wSum += w
                    }
                }
                val shadowBoost = if (y0 < 0.18f) 1.0f else 0.45f
                val blend = (s * shadowBoost).coerceIn(0f, 0.92f)
                val uAvg = sumU / max(wSum, 1e-6f)
                val vAvg = sumV / max(wSum, 1e-6f)
                val uNew = u0 + (uAvg - u0) * blend
                val vNew = v0 + (vAvg - v0) * blend
                val rNew = max(0f, y0 + uNew)
                val bNew = max(0f, y0 + vNew)
                val gNew = max(0f, (y0 - 0.2126f * rNew - 0.0722f * bNew) / 0.7152f)
                out[cIdx] = rNew
                out[cIdx + 1] = gNew
                out[cIdx + 2] = bNew
            }
        }
        return out
    }

    private fun laplacianSharpnessScore(luma: FloatArray, width: Int, height: Int): Float {
        if (width < 4 || height < 4 || luma.size.toLong() < width.toLong() * height.toLong()) return 0f
        var sum = 0.0
        var count = 0
        val step = max(2, minOf(width, height) / 64)
        var y = 1
        while (y < height - 1) {
            var x = 1
            while (x < width - 1) {
                val c = luma[y * width + x]
                val lap = 4f * c - luma[y * width + x - 1] - luma[y * width + x + 1] -
                    luma[(y - 1) * width + x] - luma[(y + 1) * width + x]
                if (lap.isFinite()) {
                    sum += abs(lap)
                    count++
                }
                x += step
            }
            y += step
        }
        return if (count > 0) (sum / count).toFloat() else 0f
    }

    /**
     * Executes the complete Universal Night Mode Pro Stack across linear RGB frames,
     * chaining dark shading thermal-banding removal, sigma-clipped merge, chroma cleanup,
     * and fast bilateral local tone mapping.
     */
    fun executePlannedMerge(
        frames: List<FloatArray>,
        width: Int,
        height: Int,
        config: UniversalNightModePlanner.NightModeConfig,
        plan: UniversalNightModePlanner.NightModePlan,
        darkFrame: FloatArray? = null,
    ): FloatArray? {
        val sizeLong = width.toLong() * height.toLong() * 3L
        if (frames.isEmpty() || width < 8 || height < 8 || sizeLong !in 1L..Int.MAX_VALUE.toLong()) return null
        val size = sizeLong.toInt()
        if (frames.any { it.size < size }) return null

        // Gyro Shake Auto-Abort: if excessive shake occurs mid-burst, keep the sharper subset.
        val usableFrames = if (motionState.value.smoothedRadPerSec > 0.35f && frames.size > 2) {
            frames.take((frames.size / 2).coerceAtLeast(2))
        } else {
            frames
        }

        val total = usableFrames.size
        UniversalNightModePlanner.clearCancelStack()
        UniversalNightModePlanner.updateStackProgress(active = true, current = 0, total = total)
        try {
            val collected = ArrayList<FloatArray>(usableFrames.size)
            for ((idx, frame) in usableFrames.withIndex()) {
                if (idx >= 2 && UniversalNightModePlanner.isCancelStackRequested()) {
                    // User tapped Stop & Merge during long Astro/Night stack — finish early cleanly.
                    break
                }
                UniversalNightModePlanner.updateStackProgress(active = true, current = idx + 1, total = total)
                collected.add(
                    if (config.darkShadingCorrection) {
                        DarkShadingCorrector.removeThermalBanding(frame, width, height)
                    } else frame,
                )
            }
            val prepared = collected

            // #3 Wire PyramidMotionAligner & StarFieldDriftAligner when enabled
            val aligned = if (prepared.size >= 2 && (config.starFieldAlign || config.motionRejectAlign)) {
                val ref = prepared[0]
                val refLuma = FloatArray(width * height) { i ->
                    val p = i * 3
                    0.2126f * ref[p] + 0.7152f * ref[p + 1] + 0.0722f * ref[p + 2]
                }
                val refStars = if (config.starFieldAlign) {
                    StarFieldDriftAligner.detectStars(refLuma, width, height)
                } else emptyList()
                prepared.mapIndexed { idx, cand ->
                    if (idx == 0) {
                        cand
                    } else {
                        val candLuma = FloatArray(width * height) { i ->
                            val p = i * 3
                            0.2126f * cand[p] + 0.7152f * cand[p + 1] + 0.0722f * cand[p + 2]
                        }
                        val (dx, dy) = if (config.starFieldAlign && refStars.size >= 3) {
                            val candStars = StarFieldDriftAligner.detectStars(candLuma, width, height)
                            val drift = StarFieldDriftAligner.estimateDrift(refStars, candStars)
                            if (drift.matchedStars >= 3) {
                                kotlin.math.round(drift.dx).toInt() to kotlin.math.round(drift.dy).toInt()
                            } else if (config.motionRejectAlign) {
                                val tile = PyramidMotionAligner.alignTile(
                                    refLuma = refLuma,
                                    candLuma = candLuma,
                                    width = width,
                                    height = height,
                                    tileX = (width / 2 - 8).coerceAtLeast(0),
                                    tileY = (height / 2 - 8).coerceAtLeast(0),
                                )
                                if (tile.confidence >= 0.25f) tile.dx to tile.dy else 0 to 0
                            } else {
                                0 to 0
                            }
                        } else if (config.motionRejectAlign) {
                            val tile = PyramidMotionAligner.alignTile(
                                refLuma = refLuma,
                                candLuma = candLuma,
                                width = width,
                                height = height,
                                tileX = (width / 2 - 8).coerceAtLeast(0),
                                tileY = (height / 2 - 8).coerceAtLeast(0),
                            )
                            if (tile.confidence >= 0.25f) tile.dx to tile.dy else 0 to 0
                        } else {
                            0 to 0
                        }
                        if (dx == 0 && dy == 0) {
                            cand
                        } else {
                            val shifted = FloatArray(size)
                            for (y in 0 until height) {
                                val sy = (y + dy).coerceIn(0, height - 1)
                                for (x in 0 until width) {
                                    val sx = (x + dx).coerceIn(0, width - 1)
                                    val dst = (y * width + x) * 3
                                    val src = (sy * width + sx) * 3
                                    shifted[dst] = cand[src]
                                    shifted[dst + 1] = cand[src + 1]
                                    shifted[dst + 2] = cand[src + 2]
                                }
                            }
                            shifted
                        }
                    }
                }
            } else {
                prepared
            }

            // Lighten-Max composite for Star-Trail / Light Painting mode
            val merged = if (config.lightTrailComposite && aligned.size >= 2) {
                val out = aligned[0].copyOf()
                for (i in 1 until aligned.size) {
                    val f = aligned[i]
                    for (p in 0 until size) {
                        if (f[p] > out[p]) out[p] = f[p]
                    }
                }
                out
            } else {
                mergeNightOrAstroStack(
                    frames = aligned,
                    width = width,
                    height = height,
                    darkFrame = darkFrame,
                    isAstro = plan.enableSigmaOutlierClip,
                )
            }

            val cleaned = if (config.chromaCleanup && plan.enableChromaDenoise) {
                applyFastChromaDenoise(merged, width, height, config.shadowCleanStrength)
            } else merged

            // Anti-Orange Sodium-Lamp WB Neutralizer (proportional balance without clipping HDR >1.0 channels)
            if (config.antiOrangeWb) {
                var p = 0
                while (p + 2 < size) {
                    cleaned[p] = (cleaned[p] * 0.89f).coerceAtLeast(0f)
                    cleaned[p + 1] = (cleaned[p + 1] * 0.96f).coerceAtLeast(0f)
                    cleaned[p + 2] = (cleaned[p + 2] * 1.12f).coerceAtLeast(0f)
                    p += 3
                }
            }

            // Night Tone Style (luminance-preserving so hues stay natural)
            when (config.toneStyle) {
                UniversalNightModePlanner.NightToneStyle.TRUE_NIGHT -> {
                    var p = 0
                    while (p + 2 < size) {
                        val r = cleaned[p].coerceAtLeast(0f)
                        val g = cleaned[p + 1].coerceAtLeast(0f)
                        val b = cleaned[p + 2].coerceAtLeast(0f)
                        val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(1e-5f, 1f)
                        val target = (luma * luma * 0.25f + luma * 0.75f).coerceIn(0f, 1f)
                        val scale = target / luma
                        cleaned[p] = r * scale
                        cleaned[p + 1] = g * scale
                        cleaned[p + 2] = b * scale
                        p += 3
                    }
                }
                UniversalNightModePlanner.NightToneStyle.BRIGHT -> {
                    var p = 0
                    while (p + 2 < size) {
                        val r = cleaned[p].coerceAtLeast(0f)
                        val g = cleaned[p + 1].coerceAtLeast(0f)
                        val b = cleaned[p + 2].coerceAtLeast(0f)
                        val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(1e-5f, 1f)
                        val target = kotlin.math.sqrt(luma * 0.35f + luma * luma * 0.65f).coerceIn(0f, 1f)
                        val scale = (target / luma).coerceAtMost(2.5f)
                        cleaned[p] = r * scale
                        cleaned[p + 1] = g * scale
                        cleaned[p + 2] = b * scale
                        p += 3
                    }
                }
                UniversalNightModePlanner.NightToneStyle.BALANCED -> Unit
            }

            val rustNightDone = com.hinnka.mycamera.nativebridge.RustImageEngine.nightPostProcessLinearRgbInPlace(
                rgb = cleaned,
                width = width,
                height = height,
                hotPixelClean = config.darkCurrentHotPixelClean,
                lightPollutionReject = config.astroLightPollutionReject,
                wienerDenoise = config.wienerFrequencyDenoise,
                psfDeconv = config.psfStarDeconvolution,
            )
            if (!rustNightDone && config.darkCurrentHotPixelClean && width >= 4 && height >= 4) {
                // Remove isolated thermal hot pixels & subtle dark-current pedestal before tone lift
                val stride = width * 3
                for (y in 1 until height - 1) {
                    val rowOff = y * stride
                    for (x in 1 until width - 1) {
                        val idx = rowOff + x * 3
                        for (c in 0..2) {
                            val v = cleaned[idx + c]
                            val nAvg = 0.25f * (cleaned[idx - 3 + c] + cleaned[idx + 3 + c] + cleaned[idx - stride + c] + cleaned[idx + stride + c])
                            if (v > nAvg * 2.8f + 0.04f) cleaned[idx + c] = nAvg
                        }
                    }
                }
            }
            if (!rustNightDone && config.astroLightPollutionReject) {
                // Subtract warm sodium/LED low-luminance city-glow pedestal cleanly
                var sr = 0.0; var sg = 0.0; var sb = 0.0; var cnt = 0
                val stepPx = maxOf(1, (width * height) / 4096)
                var p = 0
                while (p + 2 < size) {
                    val r = cleaned[p]; val g = cleaned[p + 1]; val b = cleaned[p + 2]
                    val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    if (y in 0.008f..0.16f) { sr += r; sg += g; sb += b; cnt++ }
                    p += stepPx * 3
                }
                if (cnt >= 32) {
                    val avgR = (sr / cnt).toFloat(); val avgG = (sg / cnt).toFloat(); val avgB = (sb / cnt).toFloat()
                    val minC = minOf(avgR, minOf(avgG, avgB))
                    val subR = ((avgR - minC) * 0.45f).coerceIn(0f, 0.035f)
                    val subG = ((avgG - minC) * 0.45f).coerceIn(0f, 0.025f)
                    val subB = ((avgB - minC) * 0.45f).coerceIn(0f, 0.020f)
                    p = 0
                    while (p + 2 < size) {
                        val y = 0.2126f * cleaned[p] + 0.7152f * cleaned[p + 1] + 0.0722f * cleaned[p + 2]
                        val bgW = (1f - (y / 0.30f).coerceIn(0f, 1f))
                        cleaned[p] = (cleaned[p] - subR * bgW).coerceAtLeast(0f)
                        cleaned[p + 1] = (cleaned[p + 1] - subG * bgW).coerceAtLeast(0f)
                        cleaned[p + 2] = (cleaned[p + 2] - subB * bgW).coerceAtLeast(0f)
                        p += 3
                    }
                }
            }
            if (!rustNightDone && config.wienerFrequencyDenoise && width >= 4 && height >= 4) {
                // Fast adaptive Wiener shrinkage on low-SNR dark regions (preserves crisp stars & edges)
                val stride = width * 3
                val noiseVar = 0.00035f
                for (y in 1 until height - 1) {
                    val rowOff = y * stride
                    for (x in 1 until width - 1) {
                        val idx = rowOff + x * 3
                        val l = 0.2126f * cleaned[idx] + 0.7152f * cleaned[idx + 1] + 0.0722f * cleaned[idx + 2]
                        if (l < 0.22f) {
                            for (c in 0..2) {
                                val v = cleaned[idx + c]
                                val nAvg = 0.25f * (cleaned[idx - 3 + c] + cleaned[idx + 3 + c] + cleaned[idx - stride + c] + cleaned[idx + stride + c])
                                val diff = v - nAvg
                                val sigVar = (diff * diff - noiseVar).coerceAtLeast(0f)
                                val wGain = sigVar / (sigVar + noiseVar)
                                cleaned[idx + c] = nAvg + wGain * diff
                            }
                        }
                    }
                }
            }
            if (!rustNightDone && config.psfStarDeconvolution && width >= 4 && height >= 4) {
                // Gentle halo-free PSF tightening on bright pinpoint stars & distant lamps
                val stride = width * 3
                for (y in 1 until height - 1) {
                    val rowOff = y * stride
                    for (x in 1 until width - 1) {
                        val idx = rowOff + x * 3
                        val l = 0.2126f * cleaned[idx] + 0.7152f * cleaned[idx + 1] + 0.0722f * cleaned[idx + 2]
                        if (l > 0.42f) {
                            for (c in 0..2) {
                                val v = cleaned[idx + c]
                                val nAvg = 0.25f * (cleaned[idx - 3 + c] + cleaned[idx + 3 + c] + cleaned[idx - stride + c] + cleaned[idx + stride + c])
                                val boost = ((v - nAvg) * 0.28f).coerceIn(-0.08f, 0.14f)
                                cleaned[idx + c] = (v + boost).coerceIn(0f, 1f)
                            }
                        }
                    }
                }
            }

            return if (config.bilateralLocalTone && !config.lightTrailComposite) {
                FastBilateralNightTone.apply(cleaned, width, height)
            } else cleaned
        } finally {
            UniversalNightModePlanner.updateStackProgress(active = false, current = 0, total = 0)
        }
    }

    companion object {
        private const val GYRO_WINDOW_NS = 1_460_000_000L // ~1.46s smoothing window

        /**
         * Optional post-capture neural brightening using the bundled offline `night_v3.onnx`
         * model when [UniversalNightModePlanner.NightModeConfig.autoAiNightV3] is enabled.
         */
        fun applyAutoAiNightBoostIfEnabled(
            context: Context,
            bitmap: android.graphics.Bitmap,
        ): android.graphics.Bitmap {
            val cfg = UniversalNightModePlanner.config.value
            if (!cfg.enabled || !cfg.autoAiNightV3 || bitmap.isRecycled) return bitmap
            val res = DeviceCapabilityProfile.current()?.resources
            if (res != null && (res.lowMemory || res.backoffScale < 0.5f)) return bitmap
            return runCatching {
                com.hinnka.mycamera.ml.OnnxEnhancementRunner.runTiledRgb(
                    context = context,
                    modelName = "night_v3.onnx",
                    source = bitmap,
                    tileSize = 256,
                    scale = 1,
                ) ?: bitmap
            }.getOrDefault(bitmap)
        }
        private const val TRIPOD_STILL_THRESHOLD_RAD_S = 0.015f
        private const val ASTRO_OUTLIER_SIGMA = 3.5f
    }
}
