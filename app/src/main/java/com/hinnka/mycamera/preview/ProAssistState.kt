package com.hinnka.mycamera.preview

import com.hinnka.mycamera.model.MultipleExposureBlend
import com.hinnka.mycamera.model.MultipleExposureShutter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared live state for Pro Focus Peaking styles, IRE False-Color/Zebra monitor,
 * and Multiple Exposure capture controls.
 */
data class ProAssistConfig(
    val peakingStyle: FocusPeakingStyle = FocusPeakingStyle.OFF,
    val peakingColor: FocusPeakingColor = FocusPeakingColor.RED,
    val ireSettings: IreSettings = IreSettings.DEFAULT,
    val waveformMode: WaveformMonitorRenderer.Mode = WaveformMonitorRenderer.Mode.OFF,
    val multipleExposureEnabled: Boolean = false,
    val multipleExposureBlend: MultipleExposureBlend = MultipleExposureBlend.SCREEN,
    val multipleExposureShutter: MultipleExposureShutter = MultipleExposureShutter.MANUAL_2,
)

object ProAssistState {
    private val _config = MutableStateFlow(ProAssistConfig())
    val config: StateFlow<ProAssistConfig> = _config.asStateFlow()

    fun setPeakingStyle(style: FocusPeakingStyle) {
        _config.value = _config.value.copy(peakingStyle = style)
    }

    fun setPeakingColor(color: FocusPeakingColor) {
        _config.value = _config.value.copy(peakingColor = color)
    }

    fun setIreSettings(settings: IreSettings) {
        _config.value = _config.value.copy(ireSettings = settings)
    }

    fun setWaveformMode(mode: WaveformMonitorRenderer.Mode) {
        _config.value = _config.value.copy(waveformMode = mode)
    }

    fun setMultipleExposureEnabled(enabled: Boolean) {
        _config.value = _config.value.copy(multipleExposureEnabled = enabled)
    }

    fun setMultipleExposureBlend(blend: MultipleExposureBlend) {
        _config.value = _config.value.copy(multipleExposureBlend = blend)
    }

    fun setMultipleExposureShutter(shutter: MultipleExposureShutter) {
        _config.value = _config.value.copy(multipleExposureShutter = shutter)
    }
}
