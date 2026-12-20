package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

enum class MultiExposureBlendMode(val label: String) {
    ADD("Add"),
    SCREEN("Screen"),
    LIGHTEN("Lighten"),
    AVERAGE("Average"),
    ;

    fun next(): MultiExposureBlendMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Multi-Exposure controller: captures 2–4 linear frames with selectable linear blend modes
 * (*Add, Screen, Lighten, Average*) and exposes translucent ghost overlay state for the previous frame.
 */
class MultiExposureCapture {
    data class SessionState(
        val enabled: Boolean = false,
        val targetCount: Int = 2,
        val capturedCount: Int = 0,
        val blendMode: MultiExposureBlendMode = MultiExposureBlendMode.SCREEN,
        val ghostOverlayAlpha: Float = 0.42f,
    )

    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private var blendedBuffer: FloatArray? = null

    fun setEnabled(enabled: Boolean) {
        if (!enabled) reset()
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun setTargetCount(count: Int) {
        _state.value = _state.value.copy(targetCount = count.coerceIn(2, 4))
    }

    fun setBlendMode(mode: MultiExposureBlendMode) {
        _state.value = _state.value.copy(blendMode = mode)
    }

    @Synchronized
    fun addLinearFrame(frameLinearRgb: FloatArray): FloatArray {
        val cur = blendedBuffer
        val st = _state.value
        val result = if (cur == null || cur.size != frameLinearRgb.size || st.capturedCount == 0) {
            frameLinearRgb.copyOf()
        } else {
            val n = st.capturedCount.toFloat()
            FloatArray(cur.size) { i ->
                val a = max(0f, cur[i])
                val b = max(0f, frameLinearRgb[i])
                when (st.blendMode) {
                    MultiExposureBlendMode.ADD -> a + b
                    MultiExposureBlendMode.SCREEN -> 1f - (1f - min(1f, a)) * (1f - min(1f, b))
                    MultiExposureBlendMode.LIGHTEN -> max(a, b)
                    MultiExposureBlendMode.AVERAGE -> (a * n + b) / (n + 1f)
                }
            }
        }
        blendedBuffer = result
        _state.value = st.copy(capturedCount = st.capturedCount + 1)
        return result.copyOf()
    }

    @Synchronized
    fun reset() {
        blendedBuffer = null
        _state.value = _state.value.copy(capturedCount = 0)
    }
}
