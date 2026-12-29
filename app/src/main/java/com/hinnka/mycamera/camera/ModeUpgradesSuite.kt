package com.hinnka.mycamera.camera

import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * Pure, universal helpers powering the 7-mode upgrade suite:
 * - Photo: Smart Action/Pet Freeze shutter cap
 * - Macro: Flash diffuser bias & gyro stillness check
 * - Night: Bundled V2/V3 model resolver & tripod auto-detect
 * - Portrait: Luminance-edge refined alpha
 * - Video: Real 1st-order IIR high-pass audio filter (Wind Cut 120Hz / Voice Focus 220Hz)
 */
object ModeUpgradesSuite {

    /** Photo: fast shutter cap in ns when moving subject delta is detected. */
    fun computeActionFreezeShutterCapNs(motionDelta: Float): Long? {
        if (!motionDelta.isFinite() || motionDelta < 0.08f) return null
        val denom = when {
            motionDelta >= 0.35f -> 500L
            motionDelta >= 0.20f -> 250L
            else -> 160L
        }
        return 1_000_000_000L / denom
    }

    /** Macro: gentle negative EV step (~-0.7 EV) to prevent close-up flash blowout. */
    fun macroFlashDiffuserBiasEv(enabled: Boolean): Int = if (enabled) -2 else 0

    /** Macro: returns true when gyro angular velocity magnitude is calm enough for razor-sharp close-up stacking. */
    fun isGyroStill(gyroRadPerSec: Float, threshold: Float = 0.08f): Boolean =
        gyroRadPerSec.isFinite() && kotlin.math.abs(gyroRadPerSec) <= threshold

    /** Night: maps user toggle ("V2" / "V3") to bundled offline asset path. */
    fun resolveNightBundledAsset(choice: String): String =
        if (choice.equals("V2", ignoreCase = true)) "night_models/night_v2.tflite"
        else "night_models/night_v3.tflite"

    /** Night: tripod stability detector based on gyro variance. */
    fun isTripodStable(gyroVariance: Float): Boolean =
        gyroVariance.isFinite() && gyroVariance < 0.0004f

    /** Portrait: luminance-edge guided mask feathering to reduce hair/glasses halos. */
    fun edgeRefinedAlpha(origMask: Float, lumaGrad: Float): Float {
        if (!origMask.isFinite()) return 0f
        val m = origMask.coerceIn(0f, 1f)
        val g = if (lumaGrad.isFinite()) lumaGrad.coerceIn(0f, 1f) else 0f
        val contrast = 1f + g * 1.4f
        return (((m - 0.5f) * contrast) + 0.5f).coerceIn(0f, 1f)
    }

    /**
     * Hybrid Coarse Depth: blends fast coarse depth (DA3 Small) with the bundled selfie/hair matte
     * guided by local luminance edges for crisp fine-hair cutouts at ~8-10x Depth Pro 2 speed.
     */
    fun combineHybridCoarseDepthAlpha(depthAlpha: Float, matteAlpha: Float, lumaGrad: Float): Float {
        val d = if (depthAlpha.isFinite()) depthAlpha.coerceIn(0f, 1f) else 0f
        val m = if (matteAlpha.isFinite()) matteAlpha.coerceIn(0f, 1f) else d
        val g = if (lumaGrad.isFinite()) lumaGrad.coerceIn(0f, 1f) else 0f
        // Trust the hair/person matte more strongly along high-frequency strand edges
        val matteWeight = (0.35f + 0.45f * g).coerceIn(0.35f, 0.80f)
        val fused = d * (1f - matteWeight) + m * matteWeight
        return edgeRefinedAlpha(fused, g)
    }

    /**
     * Video: stateful 1st-order high-pass audio filter for outdoor vlogs.
     * Modes: `"OFF"`, `"WIND_CUT"` (120 Hz), `"VOICE_FOCUS"` (220 Hz).
     */
    private val hpfLock = Any()
    private var hpfPrevX: Float = 0f
    private var hpfPrevY: Float = 0f
    private var hpfLastMode: String = "OFF"
    private var hpfLastRate: Int = 0

    fun resetAudioFilter() = synchronized(hpfLock) {
        hpfPrevX = 0f
        hpfPrevY = 0f
        hpfLastMode = "OFF"
        hpfLastRate = 0
    }

    fun applyHighPassAudioFilter(
        samples: ShortArray,
        sampleRate: Int,
        mode: String,
    ) = synchronized(hpfLock) {
        val normMode = mode.uppercase()
        val cutoffHz = when (normMode) {
            "WIND_CUT" -> 120.0
            "VOICE_FOCUS" -> 220.0
            else -> {
                hpfPrevX = 0f
                hpfPrevY = 0f
                hpfLastMode = "OFF"
                hpfLastRate = 0
                return
            }
        }
        if (samples.isEmpty() || sampleRate <= 0) return
        if (hpfLastMode != normMode || hpfLastRate != sampleRate) {
            hpfPrevX = 0f
            hpfPrevY = 0f
            hpfLastMode = normMode
            hpfLastRate = sampleRate
        }
        // Step 5: native Rust stateful high-pass filter with soft tanh limiter
        com.hinnka.mycamera.nativebridge.RustImageEngine.highPassFilterI16InPlace(
            samples = samples,
            sampleRate = sampleRate,
            cutoffHz = cutoffHz.toFloat(),
            prevX = hpfPrevX,
            prevY = hpfPrevY,
        )?.let { (nextX, nextY) ->
            if (nextX.isFinite() && nextY.isFinite()) {
                hpfPrevX = nextX
                hpfPrevY = nextY
            } else {
                hpfPrevX = 0f
                hpfPrevY = 0f
            }
            return
        }
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / sampleRate.toDouble()
        val alpha = (rc / (rc + dt)).toFloat()
        var prevX = hpfPrevX
        var prevY = hpfPrevY
        for (i in samples.indices) {
            val x = samples[i].toFloat()
            val y = alpha * (prevY + x - prevX)
            prevX = x
            prevY = y
            samples[i] = y.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        hpfPrevX = prevX
        hpfPrevY = prevY
    }
}
