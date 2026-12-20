package com.hinnka.mycamera.camera

import android.hardware.camera2.CameraCharacteristics

/**
 * Lens-aware Macro Mode with close-up presets, selecting the closest-focus back lens
 * dynamically via [DeviceCapabilityProfile].
 */
enum class MacroPreset(
    val label: String,
    val exposureBiasEv: Float,
    val contrastBoost: Float,
    val saturationBoost: Float,
) {
    FLOWERS_DROPLETS("Flowers & droplets", 0.2f, 0.08f, 0.12f),
    MOVING_SUBJECTS("Moving subjects", 0.0f, 0.05f, 0.04f),
    NATURAL_DETAIL("Natural detail", 0.0f, 0.04f, 0.0f),
    PRODUCT_TRIPOD("Product / tripod", 0.1f, 0.10f, 0.02f),
}

data class MacroModeState(
    val enabled: Boolean = false,
    val preset: MacroPreset = MacroPreset.NATURAL_DETAIL,
    val selectedCameraId: String? = null,
)

object MacroModeController {
    /**
     * Picks the back-facing lens best suited for close-up macro focusing from
     * [DeviceCapabilityProfile] (preferring ultra-wide / shortest focal length back lenses).
     */
    fun selectClosestFocusLens(
        snapshot: DeviceCapabilityProfile.Snapshot? = DeviceCapabilityProfile.current(),
    ): DeviceCapabilityProfile.LensCapability? {
        val backLenses = snapshot?.lenses?.filter {
            it.lensFacing == CameraCharacteristics.LENS_FACING_BACK
        }.orEmpty()
        if (backLenses.isEmpty()) return null
        return backLenses.minByOrNull { lens ->
            lens.focalLengths.minOrNull() ?: Float.MAX_VALUE
        }
    }
}
