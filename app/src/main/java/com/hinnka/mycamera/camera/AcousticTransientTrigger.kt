package com.hinnka.mycamera.camera

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Acoustic Transient Trigger & Wind-Gust Exposure Guard.
 *
 * Uses lightweight Goertzel band-energy probes on PCM 16-bit audio buffers to trigger
 * hands-free captures on claps, splashes, or thunder — and estimate low-frequency
 * wind rumble so long exposures can cap automatically before tripod shake ruins a shot.
 */
object AcousticTransientTrigger {

    enum class TargetBand(val label: String, val centerHz: Float, val minRatio: Float) {
        CLAP("Clap / Snap", 2200f, 3.2f),
        SPLASH("Water Splash", 1400f, 2.5f),
        THUNDER("Thunder / Boom", 90f, 3.8f),
        WIND_GUST("Wind Gust Guard", 65f, 2.8f),
    }

    data class FrameAnalysis(
        val bandEnergy: Float,
        val broadbandRms: Float,
        val triggered: Boolean,
        val windShakeRisk: Float, // 0f..1f
    )

    fun analyzePcm16(
        pcm: ShortArray,
        length: Int,
        sampleRateHz: Int,
        band: TargetBand,
        noiseFloorRms: Float = 0.015f,
    ): FrameAnalysis {
        val n = length.coerceIn(0, pcm.size)
        if (n < 32 || sampleRateHz <= 0) {
            return FrameAnalysis(0f, 0f, false, 0f)
        }

        var sumSq = 0.0
        for (i in 0 until n) {
            val s = pcm[i] / 32768.0
            sumSq += s * s
        }
        val rms = sqrt(sumSq / n).toFloat()
        val bandEnergy = goertzelMagnitude(pcm, n, sampleRateHz, band.centerHz)
        val windEnergy = goertzelMagnitude(pcm, n, sampleRateHz, TargetBand.WIND_GUST.centerHz)

        val ratio = if (noiseFloorRms > 1e-6f) bandEnergy / noiseFloorRms else 0f
        val triggered = rms > noiseFloorRms * 1.6f && ratio >= band.minRatio
        val windShakeRisk = ((windEnergy / (noiseFloorRms * 6f)) - 0.3f).coerceIn(0f, 1f)

        return FrameAnalysis(
            bandEnergy = bandEnergy,
            broadbandRms = rms,
            triggered = triggered,
            windShakeRisk = windShakeRisk,
        )
    }

    private fun goertzelMagnitude(
        pcm: ShortArray,
        length: Int,
        sampleRateHz: Int,
        targetHz: Float,
    ): Float {
        val k = (0.5f + (length * targetHz) / sampleRateHz).toInt()
        val omega = (2.0 * PI * k) / length
        val coeff = 2.0 * cos(omega)
        var s0: Double
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until length) {
            s0 = (pcm[i] / 32768.0) + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val power = (s1 * s1 + s2 * s2 - coeff * s1 * s2).coerceAtLeast(0.0)
        return (sqrt(power) / length).toFloat()
    }
}
