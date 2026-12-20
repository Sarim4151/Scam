package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max

/**
 * Olympus/OM-System-style Live Composite:
 * Locks a base exposure and continuously blends `max(accumulated, newFrame)` in linear space
 * so fireworks, car light trails, and star trails paint live without overexposing the background.
 */
class LiveCompositeCapture {
    data class CompositeState(
        val isActive: Boolean = false,
        val framesBlended: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
    )

    private val _state = MutableStateFlow(CompositeState())
    val state: StateFlow<CompositeState> = _state.asStateFlow()

    private var accumulated: FloatArray? = null

    @Synchronized
    fun start(baseLinearRgb: FloatArray, width: Int, height: Int) {
        accumulated = baseLinearRgb.copyOf()
        _state.value = CompositeState(
            isActive = true,
            framesBlended = 1,
            width = width,
            height = height,
        )
    }

    /** Linear-space max-lighten composite: only brighter pixels update the accumulated buffer. */
    @Synchronized
    fun accumulateFrame(newLinearRgb: FloatArray): FloatArray? {
        val acc = accumulated ?: return null
        if (!_state.value.isActive || newLinearRgb.size != acc.size) return acc
        for (i in acc.indices) {
            acc[i] = max(acc[i], newLinearRgb[i])
        }
        _state.value = _state.value.copy(framesBlended = _state.value.framesBlended + 1)
        return acc.copyOf()
    }

    @Synchronized
    fun stop(): FloatArray? {
        val result = accumulated?.copyOf()
        _state.value = _state.value.copy(isActive = false)
        return result
    }

    @Synchronized
    fun reset() {
        accumulated = null
        _state.value = CompositeState()
    }
}
