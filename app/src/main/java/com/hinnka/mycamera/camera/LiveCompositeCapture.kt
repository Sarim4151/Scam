package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max

enum class LiveCompositeBlendMode(val label: String) {
    PEAK("Peak Light"),
    COMET_FADE("Comet Fade"),
    SMOOTH_AVERAGE("Smooth Water"),
    ;

    fun next(): LiveCompositeBlendMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Olympus/OM-System-style Live Composite with Star-Trails Peak, Comet Fade, and
 * Smooth Water Average blending modes in linear space.
 */
class LiveCompositeCapture {
    data class CompositeState(
        val isActive: Boolean = false,
        val framesBlended: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
        val blendMode: LiveCompositeBlendMode = LiveCompositeBlendMode.PEAK,
        val startedAtMs: Long = 0L,
    )

    private val _state = MutableStateFlow(CompositeState())
    val state: StateFlow<CompositeState> = _state.asStateFlow()

    private var accumulated: FloatArray? = null

    fun setBlendMode(mode: LiveCompositeBlendMode) {
        _state.value = _state.value.copy(blendMode = mode)
    }

    fun cycleBlendMode(): LiveCompositeBlendMode {
        val next = _state.value.blendMode.next()
        setBlendMode(next)
        return next
    }

    @Synchronized
    fun start(baseLinearRgb: FloatArray, width: Int, height: Int) {
        accumulated = baseLinearRgb.copyOf()
        _state.value = _state.value.copy(
            isActive = true,
            framesBlended = 1,
            width = width,
            height = height,
            startedAtMs = System.currentTimeMillis(),
        )
    }

    @Synchronized
    fun accumulateFrame(newLinearRgb: FloatArray): FloatArray? {
        val acc = accumulated ?: return null
        val cur = _state.value
        if (!cur.isActive || newLinearRgb.size != acc.size) return acc
        val n = (cur.framesBlended + 1).toFloat()
        when (cur.blendMode) {
            LiveCompositeBlendMode.PEAK -> {
                for (i in acc.indices) acc[i] = max(acc[i], newLinearRgb[i])
            }
            LiveCompositeBlendMode.COMET_FADE -> {
                for (i in acc.indices) acc[i] = max(acc[i] * 0.94f, newLinearRgb[i])
            }
            LiveCompositeBlendMode.SMOOTH_AVERAGE -> {
                val wOld = (n - 1f) / n
                val wNew = 1f / n
                for (i in acc.indices) acc[i] = acc[i] * wOld + newLinearRgb[i] * wNew
            }
        }
        _state.value = cur.copy(framesBlended = cur.framesBlended + 1)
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
        _state.value = CompositeState(blendMode = _state.value.blendMode)
    }
}
