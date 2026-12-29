package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp
import kotlin.math.ln

enum class CinemaFramingGuide(val label: String, val ratio: Float?) {
    OFF("OFF", null),
    SCOPE_239("2.39:1", 2.39f),
    UNIVISIUM_200("2.00:1", 2.00f),
    FLAT_185("1.85:1", 1.85f),
    VERTICAL_916("9:16", 9f / 16f),
    ;

    fun next(): CinemaFramingGuide {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class ZoomRampDuration(val seconds: Float, val label: String) {
    FAST_0_5S(0.5f, "0.5s"),
    MEDIUM_1_5S(1.5f, "1.5s"),
    CINEMA_3S(3.0f, "3.0s"),
    SLOW_5S(5.0f, "5.0s"),
    ;

    fun next(): ZoomRampDuration {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class RackFocusDuration(val seconds: Float, val label: String) {
    FAST_1_5S(1.5f, "1.5s"),
    MEDIUM_3S(3.0f, "3s"),
    SLOW_5S(5.0f, "5s"),
    ;

    fun next(): RackFocusDuration {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class ZoomRampState(
    val enabled: Boolean = false,
    val isRunning: Boolean = false,
    val targetZoom: Float = 2f,
    val duration: ZoomRampDuration = ZoomRampDuration.CINEMA_3S,
)

data class RackFocusState(
    val enabled: Boolean = false,
    val isPulling: Boolean = false,
    val pointA: Float? = null,
    val pointB: Float? = null,
    val atPointB: Boolean = false,
    val duration: RackFocusDuration = RackFocusDuration.MEDIUM_3S,
)

/**
 * Pure-math smoothstep easing and logarithmic zoom mapping so zooming from
 * `0.5x → 1x` feels identical to `2x → 4x`.
 */
object LogarithmicZoomScale {
    fun smoothstep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    fun zoomFromNormalized(t: Float, minZoom: Float, maxZoom: Float): Float {
        val lo = minZoom.coerceAtLeast(0.1f)
        val hi = maxZoom.coerceAtLeast(lo + 0.01f)
        return exp(ln(lo) + (ln(hi) - ln(lo)) * t.coerceIn(0f, 1f))
    }

    fun normalizedFromZoom(zoom: Float, minZoom: Float, maxZoom: Float): Float {
        val lo = minZoom.coerceAtLeast(0.1f)
        val hi = maxZoom.coerceAtLeast(lo + 0.01f)
        val z = zoom.coerceIn(lo, hi)
        return ((ln(z) - ln(lo)) / (ln(hi) - ln(lo))).coerceIn(0f, 1f)
    }

    fun shouldAutoSwitchMacro(currentFocusDiopters: Float, minFocusDistanceDiopters: Float): Boolean =
        minFocusDistanceDiopters > 0f && currentFocusDiopters >= minFocusDistanceDiopters * 0.92f
}

class ZoomRampController {
    private val _state = MutableStateFlow(ZoomRampState())
    val state: StateFlow<ZoomRampState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled, isRunning = if (!enabled) false else _state.value.isRunning)
    }

    fun cycleDuration() {
        _state.value = _state.value.copy(duration = _state.value.duration.next())
    }

    fun setTargetZoom(zoom: Float) {
        _state.value = _state.value.copy(targetZoom = zoom.coerceIn(0.5f, 20f))
    }

    fun setRunning(running: Boolean) {
        _state.value = _state.value.copy(isRunning = running)
    }
}

class RackFocusController {
    private val _state = MutableStateFlow(RackFocusState())
    val state: StateFlow<RackFocusState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(
            enabled = enabled,
            isPulling = if (!enabled) false else _state.value.isPulling,
        )
    }

    fun setPointA(diopters: Float) {
        _state.value = _state.value.copy(pointA = diopters.coerceAtLeast(0f))
    }

    fun setPointB(diopters: Float) {
        _state.value = _state.value.copy(pointB = diopters.coerceAtLeast(0f))
    }

    fun cycleDuration() {
        _state.value = _state.value.copy(duration = _state.value.duration.next())
    }

    fun setPulling(pulling: Boolean, atB: Boolean = _state.value.atPointB) {
        _state.value = _state.value.copy(isPulling = pulling, atPointB = atB)
    }

    fun reset() {
        _state.value = RackFocusState()
    }
}
