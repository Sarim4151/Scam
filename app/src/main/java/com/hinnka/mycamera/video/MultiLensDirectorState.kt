package com.hinnka.mycamera.video

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Multi-Lens Director mode state for managing simultaneous Main/Ultra-Wide/Tele/Front
 * camera framing, PIP layout, and per-channel EV lock during video production.
 */
enum class DirectorLayout(val label: String) {
    SINGLE("Single"),
    PIP_CORNER("Picture-in-Picture"),
    SPLIT_VERTICAL("Split 50/50"),
    DUAL_SIDE_BY_SIDE("Side by Side"),
}

data class MultiLensChannelSettings(
    val cameraId: String,
    val label: String,
    val enabled: Boolean = true,
    val evLocked: Boolean = false,
    val gainDb: Float = 0f,
)

data class MultiLensDirectorState(
    val enabled: Boolean = false,
    val layout: DirectorLayout = DirectorLayout.PIP_CORNER,
    val channels: List<MultiLensChannelSettings> = emptyList(),
    val activeAudioCameraId: String? = null,
)

object MultiLensDirectorController {
    private val _state = MutableStateFlow(MultiLensDirectorState())
    val state: StateFlow<MultiLensDirectorState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
    }

    fun setLayout(layout: DirectorLayout) {
        _state.update { it.copy(layout = layout) }
    }

    fun setChannels(channels: List<MultiLensChannelSettings>) {
        _state.update { it.copy(channels = channels) }
    }

    fun toggleChannelEvLock(cameraId: String) {
        _state.update { cur ->
            cur.copy(
                channels = cur.channels.map {
                    if (it.cameraId == cameraId) it.copy(evLocked = !it.evLocked) else it
                },
            )
        }
    }

    fun setActiveAudioCamera(cameraId: String?) {
        _state.update { it.copy(activeAudioCameraId = cameraId) }
    }
}
