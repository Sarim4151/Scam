package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.min

enum class VirtualNdStop(
    val label: String,
    val targetFrames: Int,
) {
    OFF("Off", 1),
    ND8("ND8", 8),
    ND16("ND16", 16),
    ND32("ND32", 32),
    ND64("ND64", 64),
    ;

    fun next(): VirtualNdStop {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Handheld Digital ND filter mode: aligns and averages linear RAW/RGB frames in real time
 * with a live accumulation progress state for silky water and light trails without a tripod.
 */
class VirtualNdCapture {
    data class AccumulationState(
        val stop: VirtualNdStop = VirtualNdStop.OFF,
        val accumulatedFrames: Int = 0,
        val targetFrames: Int = 1,
        val isActive: Boolean = false,
    ) {
        val progress: Float
            get() = if (targetFrames <= 1) 0f else (accumulatedFrames.toFloat() / targetFrames).coerceIn(0f, 1f)
    }

    private val _state = MutableStateFlow(AccumulationState())
    val state: StateFlow<AccumulationState> = _state.asStateFlow()

    private var accumBuffer: FloatArray? = null
    private var refLuma: FloatArray? = null
    private var width: Int = 0
    private var height: Int = 0
    private var count: Int = 0
    private var activeStop: VirtualNdStop = VirtualNdStop.OFF

    @Synchronized
    fun start(stop: VirtualNdStop, frameWidth: Int, frameHeight: Int) {
        activeStop = stop
        width = frameWidth
        height = frameHeight
        count = 0
        if (stop == VirtualNdStop.OFF) {
            reset()
            return
        }
        val size = frameWidth * frameHeight * 3
        accumBuffer = FloatArray(size)
        refLuma = null
        _state.value = AccumulationState(
            stop = stop,
            accumulatedFrames = 0,
            targetFrames = stop.targetFrames,
            isActive = true,
        )
    }

    /**
     * Aligns (via fast global integer shift on downsampled luma) and accumulates one linear RGB
     * frame into the running ND buffer, returning the current averaged preview buffer.
     */
    @Synchronized
    fun accumulateLinearFrame(linearRgb: FloatArray): FloatArray? {
        val buf = accumBuffer ?: return null
        if (linearRgb.size != buf.size || activeStop == VirtualNdStop.OFF) return null
        if (count >= activeStop.targetFrames) return snapshotAverage()

        val luma = FloatArray(width * height) { i ->
            val p = i * 3
            0.2126f * linearRgb[p] + 0.7152f * linearRgb[p + 1] + 0.0722f * linearRgb[p + 2]
        }

        if (count == 0) {
            refLuma = luma
            System.arraycopy(linearRgb, 0, buf, 0, linearRgb.size)
            count = 1
        } else {
            val ref = refLuma ?: luma
            val (dx, dy) = estimateFastShift(ref, luma, width, height)
            for (y in 0 until height) {
                val sy = (y + dy).coerceIn(0, height - 1)
                for (x in 0 until width) {
                    val sx = (x + dx).coerceIn(0, width - 1)
                    val dst = (y * width + x) * 3
                    val src = (sy * width + sx) * 3
                    buf[dst] += linearRgb[src]
                    buf[dst + 1] += linearRgb[src + 1]
                    buf[dst + 2] += linearRgb[src + 2]
                }
            }
            count++
        }

        _state.value = AccumulationState(
            stop = activeStop,
            accumulatedFrames = count,
            targetFrames = activeStop.targetFrames,
            isActive = count < activeStop.targetFrames,
        )
        return snapshotAverage()
    }

    @Synchronized
    fun snapshotAverage(): FloatArray? {
        val buf = accumBuffer ?: return null
        if (count <= 0) return null
        val inv = 1f / count
        return FloatArray(buf.size) { buf[it] * inv }
    }

    @Synchronized
    fun reset() {
        accumBuffer = null
        refLuma = null
        count = 0
        _state.value = AccumulationState()
    }

    private fun estimateFastShift(
        ref: FloatArray,
        cur: FloatArray,
        w: Int,
        h: Int,
        radius: Int = 4,
    ): Pair<Int, Int> {
        val step = (min(w, h) / 48).coerceAtLeast(2)
        val margin = radius + 2
        var bestDx = 0
        var bestDy = 0
        var bestSad = Float.MAX_VALUE
        for (dy in -radius..radius) {
            for (dx in -radius..radius) {
                var sad = 0f
                var n = 0
                var y = margin
                while (y < h - margin) {
                    var x = margin
                    while (x < w - margin) {
                        sad += abs(ref[y * w + x] - cur[(y + dy) * w + (x + dx)])
                        n++
                        x += step
                    }
                    y += step
                }
                val avg = if (n > 0) sad / n else Float.MAX_VALUE
                if (avg < bestSad) {
                    bestSad = avg
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return bestDx to bestDy
    }
}
