package com.hinnka.mycamera.camera

import android.hardware.camera2.CameraCharacteristics
import kotlin.math.roundToInt

/**
 * Dual-lens & Lossless In-Sensor Zoom (ISZ) advisor powered by DeviceCapabilityProfile.
 * Uses high-res RAW/remosaic main sensor crop up to the physical telephoto handoff point.
 */
object InSensorZoomController {
    data class ZoomPlan(
        val useInSensorCrop: Boolean,
        val cropFactor: Float,
        val recommendedCameraId: String,
        val label: String,
    )

    fun resolvePlan(currentCameraId: String, requestedZoom: Float): ZoomPlan {
        val profile = DeviceCapabilityProfile.current()
            ?: return ZoomPlan(false, 1f, currentCameraId, "${requestedZoom.roundToInt()}×")
        val backLenses = profile.lenses.filter { it.lensFacing == CameraCharacteristics.LENS_FACING_BACK }
        val mainLens = backLenses.firstOrNull()
        val teleLens = backLenses.firstOrNull { lens ->
            val mainF = mainLens?.focalLengths?.firstOrNull() ?: 0f
            val f = lens.focalLengths.firstOrNull() ?: 0f
            mainF > 0f && f > mainF * 1.8f
        }

        val mainF = mainLens?.focalLengths?.firstOrNull() ?: 5.5f
        val teleRatio = if (teleLens != null) {
            ((teleLens.focalLengths.firstOrNull() ?: mainF) / mainF).coerceAtLeast(2.0f)
        } else 3.0f

        val mainMaxMp = mainLens?.maxRawSize?.let { (it.width * it.height) / 1_000_000f } ?: 12f
        val supportsIsz2x = mainMaxMp >= 24f

        return when {
            teleLens != null && requestedZoom >= teleRatio -> ZoomPlan(
                useInSensorCrop = false,
                cropFactor = requestedZoom / teleRatio,
                recommendedCameraId = teleLens.cameraId,
                label = String.format("%.1f× TELE", requestedZoom),
            )
            supportsIsz2x && requestedZoom >= 1.8f && mainLens != null -> ZoomPlan(
                useInSensorCrop = true,
                cropFactor = requestedZoom.coerceAtMost(teleRatio),
                recommendedCameraId = mainLens.cameraId,
                label = String.format("%.1f× ISZ", requestedZoom),
            )
            else -> ZoomPlan(
                useInSensorCrop = false,
                cropFactor = requestedZoom,
                recommendedCameraId = currentCameraId,
                label = String.format("%.1f×", requestedZoom),
            )
        }
    }
}
