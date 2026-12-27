package com.hinnka.mycamera.camera

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real-Time Flicker Phase Lock ("Anti-Band Radar").
 *
 * Detects dominant banding frequencies (50/60/100/120 Hz or higher PWM LED frequencies)
 * from row-averaged luma variance on preview frames and computes exact safe shutter
 * speeds (integer multiples of the flicker period) to eliminate rolling-shutter banding.
 */
object FlickerPhaseLock {

    data class DetectionResult(
        val detectedHz: Float,
        val confidence: Float, // 0f..1f
        val safeShutterDenom: Int, // e.g. 100 for 1/100s, 60 for 1/60s
        val safeShutterNs: Long,
    )

    private val CANDIDATE_FREQUENCIES_HZ = floatArrayOf(50f, 60f, 100f, 120f, 240f, 480f)

    /**
     * Analyzes row-mean luma profile sampled across [readoutMs] and selects the
     * flicker frequency with the strongest periodic energy.
     */
    fun detectFlicker(
        rowLumaMeans: FloatArray,
        readoutMs: Float = 16.6f,
    ): DetectionResult {
        val rows = rowLumaMeans.size
        if (rows < 16 || readoutMs <= 0f) {
            return DetectionResult(0f, 0f, 60, 16_666_667L)
        }
        val mean = rowLumaMeans.average().toFloat().coerceAtLeast(1e-4f)
        val readoutSec = readoutMs / 1000f

        var bestFreq = 0f
        var bestScore = 0f
        for (freq in CANDIDATE_FREQUENCIES_HZ) {
            val cycles = freq * readoutSec
            if (cycles < 0.25f) continue
            var cosSum = 0.0
            var sinSum = 0.0
            for (y in 0 until rows) {
                val v = (rowLumaMeans[y] - mean) / mean
                val angle = 2.0 * Math.PI * cycles * y / rows
                cosSum += v * kotlin.math.cos(angle)
                sinSum += v * kotlin.math.sin(angle)
            }
            val score = (kotlin.math.sqrt(cosSum * cosSum + sinSum * sinSum) * 2.0 / rows).toFloat()
            if (score > bestScore) {
                bestScore = score
                bestFreq = freq
            }
        }

        val confidence = (bestScore * 6f).coerceIn(0f, 1f)
        val safeDenom = if (bestFreq > 0f) nearestSafeDenominator(bestFreq) else 60
        return DetectionResult(
            detectedHz = if (confidence >= 0.22f) bestFreq else 0f,
            confidence = confidence,
            safeShutterDenom = safeDenom,
            safeShutterNs = (1_000_000_000.0 / safeDenom).toLong(),
        )
    }

    /**
     * Returns the nearest safe shutter denominator (integer sub-multiple of flicker Hz)
     * near [preferredDenom].
     */
    fun nearestSafeDenominator(flickerHz: Float, preferredDenom: Int = 60): Int {
        if (flickerHz <= 0f) return preferredDenom.coerceAtLeast(1)
        val periodHz = flickerHz.roundToInt().coerceAtLeast(25)
        val options = (1..8).map { (periodHz / it.toFloat()).roundToInt().coerceAtLeast(1) }
        return options.minByOrNull { abs(it - preferredDenom) } ?: periodHz
    }
}
