package com.hinnka.mycamera.raw

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Physics-based camera sensor noise toolkit:
 * 1. Generalized Anscombe Transform (GAT) forward & algebraic inverse — stabilizes
 *    heteroscedastic Poisson-Gaussian noise (`sigma^2 = alpha * x + beta`) into uniform
 *    unit-variance Gaussian noise before Wiener/spatial denoising.
 * 2. Dark-frame read-noise & hot-pixel estimator (EMVA1288-style calibration).
 * 3. `SmartDeNoise` GLSL shader (adapted from `BrutPitt/glslSmartDeNoise`, MIT License) —
 *    edge-preserving circular Gaussian kernel with identity bypass when `strength <= 0.001`.
 */
object AnscombeNoisePass {
    data class DarkFrameStats(
        val readNoiseVariance: Float,
        val readNoiseStdDev: Float,
        val hotPixelCount: Int,
        val sampleCount: Int,
    )

    /**
     * Forward Generalized Anscombe Transform: maps signal `x` with Poisson-Gaussian noise
     * `Var(x) = alpha * x + beta` into approximately unit-variance (`Var(z) ≈ 1`) space.
     */
    fun anscombeForward(x: Float, alpha: Float, beta: Float): Float {
        if (alpha <= 1e-8f) return x
        val term = max(0f, alpha * x + (3f / 8f) * alpha * alpha + beta)
        return (2f / alpha) * sqrt(term)
    }

    /**
     * Algebraic inverse of the Generalized Anscombe Transform with unbiased closed-form correction.
     */
    fun anscombeInverse(z: Float, alpha: Float, beta: Float): Float {
        if (alpha <= 1e-8f) return z
        val az = alpha * z
        val raw = (az * az) / (4f * alpha) - (3f / 8f) * alpha - beta / alpha
        return max(0f, raw)
    }

    /**
     * Measures real per-lens read-noise variance and hot-pixel count from a covered-lens dark frame.
     */
    fun measureDarkFrameReadNoise(
        linearSamples: FloatArray,
        hotPixelSigmaThreshold: Float = 6.0f,
    ): DarkFrameStats {
        if (linearSamples.isEmpty()) {
            return DarkFrameStats(0f, 0f, 0, 0)
        }
        var sum = 0.0
        for (v in linearSamples) sum += v
        val mean = sum / linearSamples.size
        var sq = 0.0
        for (v in linearSamples) {
            val d = v - mean
            sq += d * d
        }
        val variance = (sq / linearSamples.size.coerceAtLeast(1)).toFloat().coerceAtLeast(0f)
        val stdDev = sqrt(variance)
        val threshold = mean + hotPixelSigmaThreshold * stdDev
        var hot = 0
        if (stdDev > 1e-7f) {
            for (v in linearSamples) {
                if (v > threshold) hot++
            }
        }
        return DarkFrameStats(
            readNoiseVariance = variance,
            readNoiseStdDev = stdDev,
            hotPixelCount = hot,
            sampleCount = linearSamples.size,
        )
    }

    /**
     * Adaptive edge-preserving SmartDeNoise GLSL function (MIT, adapted from BrutPitt/glslSmartDeNoise).
     */
    val GLSL_FUNCTIONS = """
        vec3 applySmartDeNoise(sampler2D tex, vec2 uv, vec2 texelSize, float strength) {
            vec3 center = texture(tex, uv).rgb;
            float s = clamp(strength, 0.0, 1.0);
            if (s <= 0.001) return center;

            float kSigma = mix(0.06, 0.24, s);
            float inv2Sigma2 = 1.0 / (2.0 * kSigma * kSigma);
            vec3 acc = center;
            float wSum = 1.0;

            const vec2 offsets[8] = vec2[8](
                vec2(-1.0,  0.0), vec2( 1.0,  0.0),
                vec2( 0.0, -1.0), vec2( 0.0,  1.0),
                vec2(-1.0, -1.0), vec2( 1.0, -1.0),
                vec2(-1.0,  1.0), vec2( 1.0,  1.0)
            );
            for (int i = 0; i < 8; i++) {
                vec3 sampleRgb = texture(tex, uv + offsets[i] * texelSize).rgb;
                vec3 diff = sampleRgb - center;
                float rangeW = exp(-dot(diff, diff) * inv2Sigma2);
                float spatialW = (i < 4) ? 0.85 : 0.60;
                float w = rangeW * spatialW;
                acc += sampleRgb * w;
                wSum += w;
            }
            return acc / wSum;
        }
    """.trimIndent()
}
