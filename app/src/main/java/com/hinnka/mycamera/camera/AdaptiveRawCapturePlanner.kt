package com.hinnka.mycamera.camera

/**
 * Adaptive RAW Capture Planner (inspired by AdaptiveRawCapture & IszRawDngMetadataCorrections).
 * Chooses optimal RAW burst frame count and exposure bias from ISO, zoom crop (ISZ), and motion.
 */
object AdaptiveRawCapturePlanner {
    data class RawCapturePlan(
        val frameCount: Int,
        val highlightGuardEv: Float,
        val useSpatialStrengthMap: Boolean,
        val isInSensorZoom: Boolean,
        val denoiseWeight: Float,
    )

    fun plan(
        iso: Int,
        zoomRatio: Float,
        gyroRadPerSec: Float = 0f,
        isLowLight: Boolean = false,
    ): RawCapturePlan {
        val isIsz = zoomRatio >= 1.95f && zoomRatio <= 2.35f
        val shaky = gyroRadPerSec > 0.28f
        val frames = when {
            shaky -> 3
            isLowLight || iso >= 1600 -> 8
            iso >= 800 || isIsz -> 6
            else -> 4
        }
        val evGuard = when {
            isLowLight -> -0.3f
            iso >= 800 -> -0.5f
            else -> -0.2f
        }
        val dnWeight = ((iso / 3200f) * if (isIsz) 1.15f else 1.0f).coerceIn(0.15f, 0.90f)
        return RawCapturePlan(
            frameCount = frames,
            highlightGuardEv = evGuard,
            useSpatialStrengthMap = iso >= 400 || isLowLight || isIsz,
            isInSensorZoom = isIsz,
            denoiseWeight = dnWeight,
        )
    }
}
