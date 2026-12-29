package com.hinnka.mycamera.processor

import kotlin.math.abs

/**
 * Edge-aware Spatial Denoise Strength Map generator (inspired by MgcSpatialStrengthMapGenerator).
 * Assigns high smoothing strength (~0.95) to flat noisy sky/shadow regions while protecting
 * crisp edges, hair, and fine micro-texture (~0.15) from turning waxy or plastic.
 */
object AdaptiveSpatialStrengthMap {
    /**
     * Returns a normalized `[0.15..1.0]` per-pixel denoise strength map for an ARGB pixel buffer.
     */
    fun generate(argbPixels: IntArray, width: Int, height: Int, edgeSensitivity: Float = 1.0f): FloatArray {
        val n = width * height
        if (width < 3 || height < 3 || argbPixels.size < n) return FloatArray(0)
        val lum = FloatArray(n) { i ->
            val c = argbPixels[i]
            (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f
        }
        val out = FloatArray(n) { 0.85f }
        val sens = edgeSensitivity.coerceIn(0.4f, 2.5f) * 6.5f
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val i = row + x
                val gx = abs(lum[i + 1] - lum[i - 1])
                val gy = abs(lum[i + width] - lum[i - width])
                val grad = (gx + gy) * sens
                // Shadow boost: dark flat pixels tolerate stronger smoothing without visible loss
                val shadowBoost = if (lum[i] < 0.22f) 0.15f else 0f
                val strength = (1.0f - grad + shadowBoost).coerceIn(0.15f, 1.0f)
                out[i] = strength
            }
        }
        return out
    }
}
