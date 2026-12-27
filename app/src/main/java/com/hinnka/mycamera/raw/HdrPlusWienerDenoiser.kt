package com.hinnka.mycamera.raw

import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.utils.PLog
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * HDR+ Wiener Tile Merge & Frequency-Dependent Noise Shaping.
 * Uses the lens's exact SENSOR_NOISE_PROFILE (sigma^2 = A*x + B) with overlapping
 * 16x16 tiles (32x32 in low light), motion-mismatch gating, and fine-texture preservation.
 */
class HdrPlusWienerDenoiser {
    data class TileConfig(
        val tileSize: Int,
        val overlap: Int,
        val noiseShapingRetention: Float,
    ) {
        companion object {
            fun forScene(avgLuma: Float, iso: Int): TileConfig {
                val lowLight = avgLuma < 0.18f || iso >= 800
                return if (lowLight) {
                    TileConfig(tileSize = 32, overlap = 8, noiseShapingRetention = 0.22f)
                } else {
                    TileConfig(tileSize = 16, overlap = 4, noiseShapingRetention = 0.30f)
                }
            }
        }
    }

    /**
     * Merges aligned/jittered linear RGB frames using overlapping Wiener tiles guided by
     * [noiseProfile] and applies frequency-dependent noise shaping to retain crisp fine texture.
     */
    fun mergeAndShape(
        frames: List<FloatArray>,
        width: Int,
        height: Int,
        noiseProfile: BurstSuperResProcessor.NoiseProfile,
        avgLuma: Float,
        iso: Int,
    ): FloatArray {
        require(frames.isNotEmpty()) { "HdrPlusWienerDenoiser requires >= 1 frame" }
        val tileCfg = TileConfig.forScene(avgLuma, iso)
        val superRes = BurstSuperResProcessor()
        val maxFrames = superRes.maxBurstFramesForMemory(width, height, 12)
        val cappedFrames = frames.take(maxFrames)

        // 1. Sub-pixel motion-gated burst merge
        val mergeResult = superRes.mergeAlignedFrames(
            frames = cappedFrames,
            width = width,
            height = height,
            noiseProfile = noiseProfile,
        )
        val merged = mergeResult.mergedLinear

        // 2. Generalized Anscombe Variance-Stabilizing Transform + Hann-windowed tile Wiener shrinkage
        val step = (tileCfg.tileSize - tileCfg.overlap).coerceAtLeast(8)
        val accum = FloatArray(merged.size)
        val weightSum = FloatArray(width * height)
        val frameCount = mergeResult.framesMerged.coerceAtLeast(1)
        val alpha = (noiseProfile.alpha / frameCount).coerceAtLeast(0f)
        val beta = (noiseProfile.beta / frameCount).coerceAtLeast(0f)
        val useAnscombe = alpha > 1e-6f
        val stabilized = if (useAnscombe) {
            FloatArray(merged.size) { i -> AnscombeNoisePass.anscombeForward(merged[i], alpha, beta) }
        } else {
            merged
        }

        var ty = 0
        while (ty < height) {
            val yEnd = min(height, ty + tileCfg.tileSize)
            val th = (yEnd - ty).coerceAtLeast(1)
            var tx = 0
            while (tx < width) {
                val xEnd = min(width, tx + tileCfg.tileSize)
                val tw = (xEnd - tx).coerceAtLeast(1)
                var sumY = 0f
                var count = 0
                for (y in ty until yEnd) {
                    for (x in tx until xEnd) {
                        val p = (y * width + x) * 3
                        sumY += 0.2126f * merged[p] + 0.7152f * merged[p + 1] + 0.0722f * merged[p + 2]
                        count++
                    }
                }
                val meanY = if (count > 0) sumY / count else 0f
                // In Anscombe-stabilized space noise variance is uniform (1.0).
                val sigma2 = if (useAnscombe) 1.0f else noiseProfile.varianceAt(meanY) / frameCount

                for (y in (ty + 1) until (yEnd - 1)) {
                    val wy = 0.5f - 0.5f * kotlin.math.cos(2.0 * Math.PI * (y - ty) / th).toFloat()
                    for (x in (tx + 1) until (xEnd - 1)) {
                        val wx = 0.5f - 0.5f * kotlin.math.cos(2.0 * Math.PI * (x - tx) / tw).toFloat()
                        val w = (wy * wx).coerceAtLeast(1e-3f)
                        val pix = y * width + x
                        val p = pix * 3
                        val l = (y * width + x - 1) * 3
                        val r = (y * width + x + 1) * 3
                        val u = ((y - 1) * width + x) * 3
                        val d = ((y + 1) * width + x) * 3
                        for (c in 0..2) {
                            val localMean = 0.25f * (
                                stabilized[l + c] + stabilized[r + c] +
                                    stabilized[u + c] + stabilized[d + c]
                                )
                            val detail = stabilized[p + c] - localMean
                            val signalVar = max(0f, detail * detail - sigma2)
                            val wienerGain = (signalVar / (signalVar + sigma2 + 1e-7f))
                                .coerceIn(tileCfg.noiseShapingRetention, 1f)
                            val filtered = localMean + detail * wienerGain
                            val value = if (useAnscombe) {
                                AnscombeNoisePass.anscombeInverse(filtered, alpha, beta)
                            } else {
                                filtered
                            }
                            accum[p + c] += value * w
                        }
                        weightSum[pix] += w
                    }
                }
                tx += step
            }
            ty += step
        }

        val output = FloatArray(merged.size)
        for (pix in 0 until width * height) {
            val w = weightSum[pix]
            val p = pix * 3
            if (w > 1e-5f) {
                output[p] = accum[p] / w
                output[p + 1] = accum[p + 1] / w
                output[p + 2] = accum[p + 2] / w
            } else {
                output[p] = merged[p]
                output[p + 1] = merged[p + 1]
                output[p + 2] = merged[p + 2]
            }
        }

        val snapshot = DeviceCapabilityProfile.current()
        PLog.d(
            TAG,
            "Wiener tile=${tileCfg.tileSize}x${tileCfg.tileSize} frames=$frameCount " +
                "availRamMB=${(snapshot?.resources?.availMemBytes ?: 0L) / (1024 * 1024)}",
        )
        return output
    }

    companion object {
        private const val TAG = "HdrPlusWienerDenoiser"
    }
}
