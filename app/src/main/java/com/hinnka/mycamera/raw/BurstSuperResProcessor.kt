package com.hinnka.mycamera.raw

import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import com.hinnka.mycamera.utils.PLog
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Handheld Burst Super-Resolution (Wronski et al. style sub-pixel shift-and-merge)
 * guided by per-lens SENSOR_NOISE_PROFILE (alpha, beta) and dynamically scaled by
 * live available RAM from [DeviceCapabilityProfile].
 */
class BurstSuperResProcessor {
    data class NoiseProfile(
        val alpha: Float,
        val beta: Float,
    ) {
        /** Shot + read noise variance at normalized linear signal [y]. */
        fun varianceAt(y: Float): Float = max(1e-7f, alpha * max(y, 0f) + beta)

        companion object {
            val DEFAULT = NoiseProfile(alpha = 0.0004f, beta = 0.00005f)
        }
    }

    data class SubpixelShift(
        val dx: Float,
        val dy: Float,
        val confidence: Float,
    )

    data class MergeResult(
        val mergedLinear: FloatArray,
        val width: Int,
        val height: Int,
        val framesMerged: Int,
        val noiseProfile: NoiseProfile,
    )

    /**
     * Dynamically scales max burst frame count from live `availMem` divided by single-frame
     * RAW buffer bytes, falling back safely if memory is tight.
     */
    fun maxBurstFramesForMemory(width: Int, height: Int, bytesPerPixel: Int = 2): Int {
        val snapshot = DeviceCapabilityProfile.current()
        val availBytes = snapshot?.resources?.availMemBytes ?: (512L * 1024L * 1024L)
        val frameBytes = width.toLong() * height.toLong() * bytesPerPixel.toLong()
        if (frameBytes <= 0L) return 4
        // Keep at least 256 MB headroom and use at most 40% of remaining RAM for burst frames
        val usable = ((availBytes - 256L * 1024L * 1024L) * 0.40).toLong().coerceAtLeast(frameBytes * 2L)
        val maxFrames = (usable / frameBytes).toInt().coerceIn(2, 16)
        if (snapshot?.resources?.lowMemory == true || (snapshot?.resources?.trimMemoryLevel ?: 0) >= 15) {
            return min(maxFrames, 3)
        }
        return maxFrames
    }

    /**
     * Estimates sub-pixel translation between [base] and [alt] luma planes using
     * integer search + parabolic sub-pixel refinement.
     */
    fun estimateSubpixelShift(
        base: FloatArray,
        alt: FloatArray,
        width: Int,
        height: Int,
        searchRadius: Int = 6,
    ): SubpixelShift {
        if (base.size != alt.size || width < 32 || height < 32) {
            return SubpixelShift(0f, 0f, 0f)
        }
        val margin = searchRadius + 2
        val step = max(2, min(width, height) / 96)
        var bestDx = 0
        var bestDy = 0
        var bestSad = Float.MAX_VALUE
        val sadGrid = Array(searchRadius * 2 + 1) { FloatArray(searchRadius * 2 + 1) }

        for (dy in -searchRadius..searchRadius) {
            for (dx in -searchRadius..searchRadius) {
                var sad = 0f
                var count = 0
                var y = margin
                while (y < height - margin) {
                    var x = margin
                    while (x < width - margin) {
                        val b = base[y * width + x]
                        val a = alt[(y + dy) * width + (x + dx)]
                        sad += abs(b - a)
                        count++
                        x += step
                    }
                    y += step
                }
                val normSad = if (count > 0) sad / count else Float.MAX_VALUE
                sadGrid[dy + searchRadius][dx + searchRadius] = normSad
                if (normSad < bestSad) {
                    bestSad = normSad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }

        // Quadratic sub-pixel refinement around (bestDx, bestDy)
        val ix = bestDx + searchRadius
        val iy = bestDy + searchRadius
        val subDx = if (ix in 1 until sadGrid[0].size - 1) {
            val l = sadGrid[iy][ix - 1]
            val c = sadGrid[iy][ix]
            val r = sadGrid[iy][ix + 1]
            val denom = 2f * (l - 2f * c + r)
            if (abs(denom) > 1e-6f) ((l - r) / denom).coerceIn(-0.5f, 0.5f) else 0f
        } else 0f
        val subDy = if (iy in 1 until sadGrid.size - 1) {
            val u = sadGrid[iy - 1][ix]
            val c = sadGrid[iy][ix]
            val d = sadGrid[iy + 1][ix]
            val denom = 2f * (u - 2f * c + d)
            if (abs(denom) > 1e-6f) ((u - d) / denom).coerceIn(-0.5f, 0.5f) else 0f
        } else 0f

        val confidence = (1f - bestSad * 6f).coerceIn(0f, 1f)
        return SubpixelShift(bestDx + subDx, bestDy + subDy, confidence)
    }

    /**
     * Merges a burst of linear RGB frames (`width * height * 3`) using noise-profile-guided
     * robustness weights so moving edges never ghost while static micro-detail sharpens cleanly.
     */
    fun mergeAlignedFrames(
        frames: List<FloatArray>,
        width: Int,
        height: Int,
        noiseProfile: NoiseProfile = NoiseProfile.DEFAULT,
    ): MergeResult {
        require(frames.isNotEmpty()) { "BurstSuperRes requires at least 1 frame" }
        val expectedSize = width * height * 3
        val allowedFrames = frames.take(maxBurstFramesForMemory(width, height, 6))
        val base = allowedFrames[0]
        if (allowedFrames.size == 1 || base.size != expectedSize) {
            return MergeResult(base.copyOf(), width, height, 1, noiseProfile)
        }

        // Fast C++ OpenMP / NEON-vectorized path for planar per-channel alignment & merge
        if (allowedFrames.all { it.size == expectedSize }) {
            val nativeOut = FloatArray(expectedSize)
            val pixelCount = width * height
            var allPlanesOk = true
            for (ch in 0 until 3) {
                val refPlane = FloatArray(pixelCount) { i -> base[i * 3 + ch] }
                val altPlanes = Array(allowedFrames.size - 1) { f ->
                    val alt = allowedFrames[f + 1]
                    FloatArray(pixelCount) { i -> alt[i * 3 + ch] }
                }
                val mergedPlane = NativeBurstSuperRes.mergeSafe(
                    refFrame = refPlane,
                    altFrames = altPlanes,
                    width = width,
                    height = height,
                    noiseAlpha = noiseProfile.alpha,
                    noiseBeta = noiseProfile.beta,
                )
                if (mergedPlane == null) {
                    allPlanesOk = false
                    break
                }
                for (i in 0 until pixelCount) {
                    nativeOut[i * 3 + ch] = mergedPlane[i]
                }
            }
            if (allPlanesOk) {
                return MergeResult(nativeOut, width, height, allowedFrames.size, noiseProfile)
            }
        }

        // Extract luma of base for alignment
        val baseLuma = FloatArray(width * height) { idx ->
            val p = idx * 3
            0.2126f * base[p] + 0.7152f * base[p + 1] + 0.0722f * base[p + 2]
        }

        val accum = FloatArray(expectedSize)
        val weightSum = FloatArray(width * height)
        for (i in 0 until width * height) {
            val p = i * 3
            accum[p] = base[p]
            accum[p + 1] = base[p + 1]
            accum[p + 2] = base[p + 2]
            weightSum[i] = 1f
        }

        var mergedCount = 1
        for (fIdx in 1 until allowedFrames.size) {
            val alt = allowedFrames[fIdx]
            if (alt.size != expectedSize) continue
            val altLuma = FloatArray(width * height) { idx ->
                val p = idx * 3
                0.2126f * alt[p] + 0.7152f * alt[p + 1] + 0.0722f * alt[p + 2]
            }
            val shift = estimateSubpixelShift(baseLuma, altLuma, width, height)
            if (shift.confidence < 0.15f) {
                PLog.d(TAG, "Skipping misaligned burst frame #$fIdx (conf=${shift.confidence})")
                continue
            }

            for (y in 0 until height) {
                val sy = (y + shift.dy).coerceIn(0f, (height - 1).toFloat())
                val y0 = sy.toInt()
                val y1 = min(y0 + 1, height - 1)
                val fy = sy - y0
                for (x in 0 until width) {
                    val sx = (x + shift.dx).coerceIn(0f, (width - 1).toFloat())
                    val x0 = sx.toInt()
                    val x1 = min(x0 + 1, width - 1)
                    val fx = sx - x0

                    val i00 = (y0 * width + x0) * 3
                    val i10 = (y0 * width + x1) * 3
                    val i01 = (y1 * width + x0) * 3
                    val i11 = (y1 * width + x1) * 3

                    val r = bilinear(alt[i00], alt[i10], alt[i01], alt[i11], fx, fy)
                    val g = bilinear(alt[i00 + 1], alt[i10 + 1], alt[i01 + 1], alt[i11 + 1], fx, fy)
                    val b = bilinear(alt[i00 + 2], alt[i10 + 2], alt[i01 + 2], alt[i11 + 2], fx, fy)

                    val p = (y * width + x) * 3
                    val dr = r - base[p]
                    val dg = g - base[p + 1]
                    val db = b - base[p + 2]
                    val dist2 = dr * dr + dg * dg + db * db
                    val sigma2 = noiseProfile.varianceAt(baseLuma[y * width + x])
                    val w = exp(-dist2 / (6.0f * sigma2)).coerceIn(0f, 1f) * shift.confidence

                    accum[p] += r * w
                    accum[p + 1] += g * w
                    accum[p + 2] += b * w
                    weightSum[y * width + x] += w
                }
            }
            mergedCount++
        }

        for (i in 0 until width * height) {
            val invW = 1f / max(weightSum[i], 1e-6f)
            val p = i * 3
            accum[p] *= invW
            accum[p + 1] *= invW
            accum[p + 2] *= invW
        }

        PLog.d(TAG, "BurstSuperRes merged $mergedCount/${allowedFrames.size} frames (${width}x$height)")
        return MergeResult(accum, width, height, mergedCount, noiseProfile)
    }

    private fun bilinear(c00: Float, c10: Float, c01: Float, c11: Float, fx: Float, fy: Float): Float {
        val top = c00 + (c10 - c00) * fx
        val bot = c01 + (c11 - c01) * fx
        return top + (bot - top) * fy
    }

    companion object {
        private const val TAG = "BurstSuperResProcessor"
    }
}
