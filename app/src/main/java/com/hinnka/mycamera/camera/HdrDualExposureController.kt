package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * True HDR+ Dual-Exposure Bracketing controller (short highlight-protecting frame +
 * shadow-lifting base frame) merged in linear RGBA16F via HdrPlusWienerDenoiser.
 */
class HdrDualExposureController {
    data class DualExposureState(
        val enabled: Boolean = false,
        val highlightProtectEv: Float = -2.0f,
        val shadowBaseEv: Float = 0.0f,
        val frameCount: Int = 3,
    )

    private val _state = MutableStateFlow(DualExposureState())
    val state: StateFlow<DualExposureState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        val profile = DeviceCapabilityProfile.current()
        val maxFrames = profile?.dynamicMaxRawBurstFrames?.coerceIn(2, 5) ?: 3
        _state.value = _state.value.copy(
            enabled = enabled,
            frameCount = maxFrames,
        )
    }

    fun toggle() = setEnabled(!_state.value.enabled)
}
