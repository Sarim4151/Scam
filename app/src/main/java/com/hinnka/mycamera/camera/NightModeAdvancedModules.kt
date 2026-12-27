package com.hinnka.mycamera.camera

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Four lightweight, universal, zero-dependency computational Night Mode modules:
 * 1. [DarkShadingCorrector]   — PMN-inspired row/column thermal banding removal.
 * 2. [PyramidMotionAligner]   — HDR+-inspired 2-level coarse-to-fine tile alignment + motion rejection.
 * 3. [StarFieldDriftAligner]  — AstroShoot-inspired star-centroid drift registration (robust median shift).
 * 4. [FastBilateralNightTone] — HDRNet-inspired edge-preserving local tone lift (keeps skies dark, lamps unclipped).
 */

object DarkShadingCorrector {
    /**
     * Estimates robust per-row and per-column fixed-pattern dark-shading bias from the
     * darkest pixels in a linear RGB image and subtracts banding without crushing detail.
     */
    fun removeThermalBanding(
        linearRgb: FloatArray,
        width: Int,
        height: Int,
        strength: Float = 0.85f,
    ): FloatArray {
        val s = strength.coerceIn(0f, 1f)
        if (s <= 0.01f || width < 8 || height < 8 || linearRgb.size < width * height * 3) {
            return linearRgb
        }
        val rowR = FloatArray(height)
        val rowG = FloatArray(height)
        val rowB = FloatArray(height)
        val rowCount = IntArray(height)

        // Pass 1: estimate per-row dark floor (pixels below 0.06 linear to ignore lamps/stars)
        var globalR = 0.0
        var globalG = 0.0
        var globalB = 0.0
        var globalCount = 0
        val step = max(1, width / 128)
        for (y in 0 until height) {
            var sr = 0.0
            var sg = 0.0
            var sb = 0.0
            var cnt = 0
            var x = 0
            while (x < width) {
                val i = (y * width + x) * 3
                val r = linearRgb[i]
                val g = linearRgb[i + 1]
                val b = linearRgb[i + 2]
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (luma.isFinite() && luma in 0f..0.06f) {
                    sr += r
                    sg += g
                    sb += b
                    cnt++
                }
                x += step
            }
            if (cnt >= 4) {
                rowR[y] = (sr / cnt).toFloat()
                rowG[y] = (sg / cnt).toFloat()
                rowB[y] = (sb / cnt).toFloat()
                rowCount[y] = cnt
                globalR += rowR[y]
                globalG += rowG[y]
                globalB += rowB[y]
                globalCount++
            }
        }
        if (globalCount < 4) return linearRgb
        val meanR = (globalR / globalCount).toFloat()
        val meanG = (globalG / globalCount).toFloat()
        val meanB = (globalB / globalCount).toFloat()

        // Subtract only the residual row-to-row bias relative to the global dark floor
        val out = linearRgb.copyOf()
        for (y in 0 until height) {
            if (rowCount[y] < 4) continue
            val dR = ((rowR[y] - meanR) * s).coerceIn(-0.02f, 0.02f)
            val dG = ((rowG[y] - meanG) * s).coerceIn(-0.02f, 0.02f)
            val dB = ((rowB[y] - meanB) * s).coerceIn(-0.02f, 0.02f)
            for (x in 0 until width) {
                val i = (y * width + x) * 3
                out[i] = max(0f, out[i] - dR)
                out[i + 1] = max(0f, out[i + 1] - dG)
                out[i + 2] = max(0f, out[i + 2] - dB)
            }
        }
        return out
    }
}

object PyramidMotionAligner {
    data class TileShift(val dx: Int, val dy: Int, val confidence: Float)

    /**
     * Fast 2-level coarse-to-fine tile alignment on luminance planes using L1 SAD.
     * Low-confidence tiles automatically fall back to the reference frame to eliminate ghosting.
     */
    fun alignTile(
        refLuma: FloatArray,
        candLuma: FloatArray,
        width: Int,
        height: Int,
        tileX: Int,
        tileY: Int,
        tileSize: Int = 16,
        searchRadius: Int = 6,
    ): TileShift {
        if (width <= 0 || height <= 0 || tileSize <= 0 ||
            refLuma.size.toLong() < width.toLong() * height.toLong() ||
            candLuma.size.toLong() < width.toLong() * height.toLong()
        ) {
            return TileShift(0, 0, 0f)
        }
        val safeR = searchRadius.coerceIn(1, 12)
        // Level 1: coarse search (stride 2)
        var bestDx = 0
        var bestDy = 0
        var bestErr = Float.MAX_VALUE
        var dy = -safeR
        while (dy <= safeR) {
            var dx = -safeR
            while (dx <= safeR) {
                val err = tileSad(refLuma, candLuma, width, height, tileX, tileY, tileSize, dx, dy, stride = 2)
                if (err < bestErr) {
                    bestErr = err
                    bestDx = dx
                    bestDy = dy
                }
                dx += 2
            }
            dy += 2
        }
        // Level 2: fine ±1 refinement (stride 1)
        val cx = bestDx
        val cy = bestDy
        for (ry in -1..1) {
            for (rx in -1..1) {
                val err = tileSad(refLuma, candLuma, width, height, tileX, tileY, tileSize, cx + rx, cy + ry, stride = 1)
                if (err < bestErr) {
                    bestErr = err
                    bestDx = cx + rx
                    bestDy = cy + ry
                }
            }
        }
        // Map mean L1 residual into [0..1] ghost-rejection confidence
        val conf = exp(-(bestErr * bestErr) / 0.008f).coerceIn(0f, 1f)
        return TileShift(bestDx, bestDy, conf)
    }

    private fun tileSad(
        ref: FloatArray,
        cand: FloatArray,
        w: Int,
        h: Int,
        tx: Int,
        ty: Int,
        size: Int,
        dx: Int,
        dy: Int,
        stride: Int,
    ): Float {
        var sum = 0f
        var cnt = 0
        var y = 0
        while (y < size) {
            val ry = ty + y
            val cy = ry + dy
            if (ry in 0 until h && cy in 0 until h) {
                var x = 0
                while (x < size) {
                    val rx = tx + x
                    val cx = rx + dx
                    if (rx in 0 until w && cx in 0 until w) {
                        val d = ref[ry * w + rx] - cand[cy * w + cx]
                        if (d.isFinite()) {
                            sum += abs(d)
                            cnt++
                        }
                    }
                    x += stride
                }
            }
            y += stride
        }
        return if (cnt > 0) sum / cnt else Float.MAX_VALUE
    }
}

object StarFieldDriftAligner {
    data class StarPoint(val x: Float, val y: Float, val brightness: Float)
    data class DriftOffset(val dx: Float, val dy: Float, val matchedStars: Int)

    /** Detects up to [maxStars] crisp local-peak stars above adaptive `mean + 4*sigma`. */
    fun detectStars(luma: FloatArray, width: Int, height: Int, maxStars: Int = 40): List<StarPoint> {
        if (maxStars <= 0 || width < 8 || height < 8 || luma.size.toLong() < width.toLong() * height.toLong()) return emptyList()
        val step = max(2, min(width, height) / 96)
        var sum = 0.0
        var sumSq = 0.0
        var cnt = 0
        var y = 2
        while (y < height - 2) {
            var x = 2
            while (x < width - 2) {
                val v = luma[y * width + x]
                if (v.isFinite()) {
                    sum += v
                    sumSq += v * v
                    cnt++
                }
                x += step
            }
            y += step
        }
        if (cnt < 16) return emptyList()
        val mean = (sum / cnt).toFloat()
        val variance = max(0.0, (sumSq / cnt) - mean * mean).toFloat()
        val thresh = mean + 4.0f * sqrt(variance).coerceAtLeast(0.02f)

        val peaks = ArrayList<StarPoint>(maxStars * 2)
        for (py in 2 until height - 2 step 2) {
            for (px in 2 until width - 2 step 2) {
                val c = luma[py * width + px]
                if (c <= thresh) continue
                if (c >= luma[py * width + px - 1] && c >= luma[py * width + px + 1] &&
                    c >= luma[(py - 1) * width + px] && c >= luma[(py + 1) * width + px]
                ) {
                    peaks.add(StarPoint(px.toFloat(), py.toFloat(), c))
                }
            }
        }
        return peaks.sortedByDescending { it.brightness }.take(maxStars)
    }

    /** Robust median translation offset between reference and candidate star fields. */
    fun estimateDrift(refStars: List<StarPoint>, candStars: List<StarPoint>, maxShiftPx: Float = 24f): DriftOffset {
        if (refStars.size < 3 || candStars.size < 3) return DriftOffset(0f, 0f, 0)
        val dxs = ArrayList<Float>(refStars.size)
        val dys = ArrayList<Float>(refStars.size)
        for (r in refStars) {
            var bestDist = maxShiftPx * maxShiftPx
            var bestC: StarPoint? = null
            for (c in candStars) {
                val dx = c.x - r.x
                val dy = c.y - r.y
                val d2 = dx * dx + dy * dy
                if (d2 < bestDist) {
                    bestDist = d2
                    bestC = c
                }
            }
            if (bestC != null) {
                dxs.add(bestC.x - r.x)
                dys.add(bestC.y - r.y)
            }
        }
        if (dxs.size < 3) return DriftOffset(0f, 0f, dxs.size)
        dxs.sort()
        dys.sort()
        val mid = dxs.size / 2
        return DriftOffset(dxs[mid], dys[mid], dxs.size)
    }

    /** Integer-shifted copy of a linear RGB frame to cancel star drift before stacking. */
    fun shiftLinearRgb(rgb: FloatArray, width: Int, height: Int, dx: Float, dy: Float): FloatArray {
        if (!dx.isFinite() || !dy.isFinite() || width <= 0 || height <= 0) return rgb
        val sx = dx.roundToInt()
        val sy = dy.roundToInt()
        if (sx == 0 && sy == 0 || rgb.size.toLong() < width.toLong() * height.toLong() * 3L) return rgb
        val out = FloatArray(rgb.size)
        for (y in 0 until height) {
            val srcY = (y + sy).coerceIn(0, height - 1)
            for (x in 0 until width) {
                val srcX = (x + sx).coerceIn(0, width - 1)
                val dstI = (y * width + x) * 3
                val srcI = (srcY * width + srcX) * 3
                out[dstI] = rgb[srcI]
                out[dstI + 1] = rgb[srcI + 1]
                out[dstI + 2] = rgb[srcI + 2]
            }
        }
        return out
    }
}

object FastBilateralNightTone {
    /**
     * HDRNet-inspired fast edge-preserving local tone lift:
     * lifts dark foreground subjects smoothly while anchoring night skies deep black
     * and protecting bright streetlights/neon from blowing out.
     */
    fun apply(
        linearRgb: FloatArray,
        width: Int,
        height: Int,
        liftStrength: Float = 0.72f,
    ): FloatArray {
        val s = liftStrength.coerceIn(0f, 1f)
        if (s <= 0.01f || width < 5 || height < 5 || linearRgb.size < width * height * 3) {
            return linearRgb
        }
        val luma = FloatArray(width * height)
        for (i in 0 until width * height) {
            val k = i * 3
            val y = 0.2126f * linearRgb[k] + 0.7152f * linearRgb[k + 1] + 0.0722f * linearRgb[k + 2]
            luma[i] = if (y.isFinite() && y > 0f) y else 0f
        }
        val out = FloatArray(linearRgb.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val y0 = luma[idx]
                // Compact 3x3 bilateral base estimate
                var bSum = y0 * 2f
                var wSum = 2f
                for (dy in -2..2 step 2) {
                    val ny = (y + dy).coerceIn(0, height - 1)
                    for (dx in -2..2 step 2) {
                        if (dx == 0 && dy == 0) continue
                        val nv = luma[ny * width + (x + dx).coerceIn(0, width - 1)]
                        val dl = nv - y0
                        val w = exp(-(dl * dl) / 0.018f)
                        bSum += nv * w
                        wSum += w
                    }
                }
                val base = bSum / max(wSum, 1e-6f)
                // Lift dark foregrounds (base in 0.02..0.32), keep sky blacks (<0.015) anchored & lamps (>0.65) protected
                val skyMask = ((base - 0.010f) / 0.035f).coerceIn(0f, 1f)
                val lampMask = (1f - ((base - 0.55f) / 0.35f).coerceIn(0f, 1f))
                val boost = 1f + s * 0.55f * skyMask * lampMask * (1f - base.coerceIn(0f, 1f))
                val targetY = (y0 * boost) / (1f + 0.22f * max(0f, y0 * boost - 0.70f))
                val scale = if (y0 > 1e-5f) (targetY / y0).coerceIn(0.25f, 2.2f) else 1f
                val k = idx * 3
                out[k] = max(0f, linearRgb[k] * scale)
                out[k + 1] = max(0f, linearRgb[k + 1] * scale)
                out[k + 2] = max(0f, linearRgb[k + 2] * scale)
            }
        }
        return out
    }
}
