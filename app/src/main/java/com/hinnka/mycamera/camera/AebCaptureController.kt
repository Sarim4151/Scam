package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AebMode(val shotCount: Int, val label: String, val offsetsEv: List<Float>) {
    OFF(0, "OFF", emptyList()),
    AEB_3(3, "3-Shot ±1EV", listOf(-1f, 0f, 1f)),
    AEB_5(5, "5-Shot ±2EV", listOf(-2f, -1f, 0f, 1f, 2f)),
    ;

    fun next(): AebMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class AebState(
    val mode: AebMode = AebMode.OFF,
    val isRunning: Boolean = false,
    val currentShot: Int = 0,
    val totalShots: Int = 0,
)

/**
 * Coordinates 3-shot (±1 EV) and 5-shot (±2 EV) Auto Exposure Bracketing bursts
 * clamped safely to the active lens's Camera2 `exposureCompensationRange`.
 */
class AebCaptureController {
    private val _state = MutableStateFlow(AebState())
    val state: StateFlow<AebState> = _state.asStateFlow()

    fun cycleMode(): AebMode {
        val next = _state.value.mode.next()
        _state.value = _state.value.copy(mode = next)
        return next
    }

    fun setMode(mode: AebMode) {
        _state.value = _state.value.copy(mode = mode)
    }

    fun computeStepIndices(
        mode: AebMode,
        baseEvIndex: Int,
        evStepSize: Float,
        minEvIndex: Int,
        maxEvIndex: Int,
    ): List<Int> {
        if (mode == AebMode.OFF || evStepSize <= 0f) return listOf(baseEvIndex)
        return mode.offsetsEv.map { evOffset ->
            val deltaSteps = (evOffset / evStepSize).toInt()
            (baseEvIndex + deltaSteps).coerceIn(minEvIndex, maxEvIndex)
        }
    }

    fun begin(total: Int) {
        _state.value = _state.value.copy(isRunning = true, currentShot = 0, totalShots = total)
    }

    fun markShot(shotIndexOneBased: Int) {
        _state.value = _state.value.copy(currentShot = shotIndexOneBased)
    }

    fun finish() {
        _state.value = _state.value.copy(isRunning = false, currentShot = 0, totalShots = 0)
    }
}
