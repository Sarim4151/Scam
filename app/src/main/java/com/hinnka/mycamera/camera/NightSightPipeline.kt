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

    fun startGyroMonitoring() {
        runCatching {
            gyroSensor?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    fun stopGyroMonitoring() {
        sensorManager?.unregisterListener(this)
        synchronized(samples) {
            samples.clear()
        }
    }

    fun updateAstroConfig(transform: (AstroConfig) -> AstroConfig) {
        _astroConfig.value = transform(_astroConfig.value)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val omega = sqrt(
            event.values[0] * event.values[0] +
                event.values[1] * event.values[1] +
                event.values[2] * event.values[2],
        )
        val nowNs = event.timestamp
        synchronized(samples) {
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
        val size = width * height * 3
        val cleanFrames = if (darkFrame != null && darkFrame.size == size) {
            frames.map { f -> FloatArray(size) { i -> max(0f, f[i] - darkFrame[i]) } }
        } else {
            frames
        }
        val ref = cleanFrames[0]
        if (cleanFrames.size == 1) return ref.copyOf()

        val safeVar = noiseVariance.coerceAtLeast(1e-7f)
        val astroThreshold = ASTRO_OUTLIER_SIGMA * sqrt(safeVar)
        val out = FloatArray(size)
        for (i in 0 until size) {
            val baseVal = ref[i]
            var sum = baseVal
            var wSum = 1f
            for (fIdx in 1 until cleanFrames.size) {
                val cand = cleanFrames[fIdx][i]
                val diff = cand - baseVal
                if (isAstro && abs(diff) > astroThreshold) {
                    // Reject hot pixels & airplane streaks
                    continue
                }
                val w = exp(-(diff * diff) / (6f * safeVar)).coerceIn(0f, 1f)
                sum += cand * w
                wSum += w
            }
            out[i] = sum / max(wSum, 1e-6f)
        }
        return out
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

    private fun laplacianSharpnessScore(luma: FloatArray, width: Int, height: Int): Float {
        if (width < 4 || height < 4) return 0f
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
                sum += abs(lap)
                count++
                x += step
            }
            y += step
        }
        return if (count > 0) (sum / count).toFloat() else 0f
    }

    companion object {
        private const val GYRO_WINDOW_NS = 1_460_000_000L // ~1.46s smoothing window
        private const val TRIPOD_STILL_THRESHOLD_RAD_S = 0.015f
        private const val ASTRO_OUTLIER_SIGMA = 3.5f
    }
}
