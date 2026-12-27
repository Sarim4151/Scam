package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores 3 manual focus distance presets (A / B / C) for smooth cinema rack-pulls
 * with cubic ease-in-out interpolation.
 */
data class FocusRackState(
    val presetA: Float? = null,
    val presetB: Float? = null,
    val presetC: Float? = null,
) {
    fun distanceFor(slot: Int): Float? = when (slot) {
        0 -> presetA
        1 -> presetB
        2 -> presetC
        else -> null
    }
}

object FocusRackPullPresets {
    private val _state = MutableStateFlow(FocusRackState())
    val state: StateFlow<FocusRackState> = _state.asStateFlow()

    fun saveSlot(slot: Int, focusDistance: Float) {
        if (!focusDistance.isFinite() || focusDistance < 0f) return
        val cur = _state.value
        _state.value = when (slot) {
            0 -> cur.copy(presetA = focusDistance)
            1 -> cur.copy(presetB = focusDistance)
            2 -> cur.copy(presetC = focusDistance)
            else -> cur
        }
    }

    fun clearAll() {
        _state.value = FocusRackState()
    }

    /** Smooth cubic ease-in-out interpolation from [start] to [end] at normalized progress [t] in 0..1. */
    fun interpolate(start: Float, end: Float, t: Float): Float {
        if (!start.isFinite() || !end.isFinite()) return end.coerceAtLeast(0f)
        val u = t.coerceIn(0f, 1f)
        val eased = if (u < 0.5f) 4f * u * u * u else 1f - ((-2f * u + 2f).let { it * it * it } / 2f)
        return (start + (end - start) * eased).coerceAtLeast(0f)
    }
}
