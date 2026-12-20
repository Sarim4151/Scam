package com.hinnka.mycamera.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.OutputConfiguration
import android.os.Build

/**
 * Queries physical sub-camera IDs behind logical multi-camera arrays (API 28+) and
 * routes OutputConfiguration directly to physical sensors so Ultra-Wide and Telephoto
 * lenses unlock full-res RAW and true SENSOR_NOISE_PROFILE.
 */
object PhysicalMultiLensRouter {
    data class PhysicalLensInfo(
        val logicalCameraId: String,
        val physicalCameraId: String,
        val focalLengthMm: Float,
        val supportsRaw: Boolean,
    )

    fun discoverPhysicalLenses(cameraManager: CameraManager, logicalCameraId: String): List<PhysicalLensInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        return runCatching {
            val logicalChars = cameraManager.getCameraCharacteristics(logicalCameraId)
            val physicalIds = logicalChars.physicalCameraIds
            physicalIds.mapNotNull { pid ->
                runCatching {
                    val pChars = cameraManager.getCameraCharacteristics(pid)
                    val focal = pChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
                    val caps = pChars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
                    val raw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
                    PhysicalLensInfo(logicalCameraId, pid, focal, raw)
                }.getOrNull()
            }.sortedBy { it.focalLengthMm }
        }.getOrElse { emptyList() }
    }

    fun applyPhysicalCameraRoute(outputConfig: OutputConfiguration, physicalCameraId: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !physicalCameraId.isNullOrBlank()) {
            runCatching { outputConfig.setPhysicalCameraId(physicalCameraId) }
        }
    }
}
