package com.hinnka.mycamera.camera

import android.hardware.camera2.CameraCharacteristics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

enum class MacroLensPreference(val label: String) {
    AUTO("Auto Closest"),
    ULTRAWIDE("Ultra-Wide (2-3 cm)"),
    TELEMACRO("Telemacro (3x-5x)"),
}

data class MacroModeState(
    val enabled: Boolean = false,
    val preset: MacroPreset = MacroPreset.NATURAL_DETAIL,
    val selectedCameraId: String? = null,
    // 5 Pro Macro upgrades:
    val lensPreference: MacroLensPreference = MacroLensPreference.AUTO,
    val focusPeakingEnabled: Boolean = true,
    val loupeZoomFactor: Int = 4,              // 1 (off), 4x, or 8x
    val focusStackEnabled: Boolean = false,
    val focusStackFrames: Int = 7,             // 5..9 frames
    val antiShakeShutterDenom: Int = 125,      // 1/125s+ safe shutter
    val timerSeconds: Int = 2,                 // 0 or 2s anti-shake delay
    val diffuseFillLight: Boolean = false,
    val fillLightBrightness: Float = 0.45f,
    // AI Model option for Macro mode:
    val aiModelEnabled: Boolean = false,
    val aiModelMode: String = "DETAIL_SR",   // DETAIL_SR | DENOISE | DEPTH_BOKEH
)

object MacroModeController {
    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    fun setSheetOpen(open: Boolean) {
        _sheetOpen.value = open
    }

    /**
     * Picks the back-facing lens best suited for close-up macro focusing from
     * [DeviceCapabilityProfile], honoring [preference]:
     * - [MacroLensPreference.TELEMACRO]: longest focal length back lens (greater working distance, no shadow)
     * - [MacroLensPreference.ULTRAWIDE] / [MacroLensPreference.AUTO]: shortest focal length back lens (closest focus)
     */
    fun selectClosestFocusLens(
        snapshot: DeviceCapabilityProfile.Snapshot? = DeviceCapabilityProfile.current(),
        preference: MacroLensPreference = MacroLensPreference.AUTO,
    ): DeviceCapabilityProfile.LensCapability? {
        val backLenses = snapshot?.lenses?.filter {
            it.lensFacing == CameraCharacteristics.LENS_FACING_BACK
        }.orEmpty()
        if (backLenses.isEmpty()) return null
        return when (preference) {
            MacroLensPreference.TELEMACRO -> backLenses.maxByOrNull { lens ->
                lens.focalLengths.maxOrNull() ?: 0f
            }
            MacroLensPreference.ULTRAWIDE, MacroLensPreference.AUTO -> backLenses.minByOrNull { lens ->
                lens.focalLengths.minOrNull() ?: Float.MAX_VALUE
            }
        }
    }

    /** Generates normalized manual focus-distance steps (0 = near, 1 = far) for focus stacking. */
    fun buildFocusStackSteps(
        nearFocus: Float,
        farFocus: Float,
        frameCount: Int = 7,
    ): FloatArray {
        val count = frameCount.coerceIn(5, 9)
        val n = nearFocus.coerceIn(0f, 1f)
        val f = farFocus.coerceIn(0f, 1f)
        return FloatArray(count) { i ->
            val t = i.toFloat() / (count - 1).toFloat()
            n + (f - n) * t
        }
    }
}
