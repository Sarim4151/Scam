package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Focus-Distance "Zone-Trap" Shutter controller.
 *
 * When armed with a locked manual focus distance, monitors center-frame sharpness /
 * peaking energy from preview frames and fires automatically the moment a subject
 * crosses cleanly through the chosen focal plane.
 */
object ZoneTrapFocusController {

    data class State(
        val armed: Boolean = false,
        val targetDistanceMeters: Float = 2.5f,
        val triggerThreshold: Float = 0.62f,
        val lastSharpness: Float = 0f,
        val cooldownMs: Long = 900L,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var lastTriggerMs = 0L

    fun arm(targetDistanceMeters: Float = 2.5f, threshold: Float = 0.62f) {
        _state.value = _state.value.copy(
            armed = true,
            targetDistanceMeters = targetDistanceMeters.coerceIn(0.15f, 100f),
            triggerThreshold = threshold.coerceIn(0.25f, 0.95f),
        )
    }

    fun disarm() {
        _state.value = _state.value.copy(armed = false)
    }

    /**
     * Feeds normalized center-zone sharpness (`0f..1f`). Returns `true` when the shutter
     * should fire immediately (respecting cooldown debounce).
     */
    fun onSharpnessSample(normalizedSharpness: Float, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cur = _state.value
        val s = normalizedSharpness.coerceIn(0f, 1f)
        _state.value = cur.copy(lastSharpness = s)
        if (!cur.armed) return false
        if (nowMs - lastTriggerMs < cur.cooldownMs) return false
        if (s >= cur.triggerThreshold) {
            lastTriggerMs = nowMs
            return true
        }
        return false
    }
}
