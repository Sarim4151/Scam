package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Viewfinder histogram display modes with live highlight/shadow clipping telemetry.
 */
enum class LiveHistogramMode(val label: String) {
    LUMA("Luma"),
    RGB_OVERLAY("RGB Overlay"),
    RGB_PARADE("RGB Parade");

    fun next(): LiveHistogramMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class ClipStats(
    val shadowCrushPercent: Float = 0f,
    val highlightClipPercent: Float = 0f,
)

object LiveHistogramState {
    private val _mode = MutableStateFlow(LiveHistogramMode.LUMA)
    val mode: StateFlow<LiveHistogramMode> = _mode.asStateFlow()

    fun cycleMode() {
        _mode.value = _mode.value.next()
    }

    /**
     * Computes exact shadow-crush (%) and highlight-clip (%) from any normalized or raw
     * histogram bin array (first 2% of bins = shadow crush, last 2% = highlight clip).
     */
    fun computeClipPercentages(bins: FloatArray): ClipStats {
        if (bins.isEmpty()) return ClipStats()
        var total = 0f
        for (v in bins) if (v > 0f) total += v
        if (total <= 1e-6f) return ClipStats()
        val edge = (bins.size / 50).coerceAtLeast(1)
        var low = 0f
        var high = 0f
        for (i in 0 until edge) low += bins[i].coerceAtLeast(0f)
        for (i in (bins.size - edge) until bins.size) high += bins[i].coerceAtLeast(0f)
        return ClipStats(
            shadowCrushPercent = (low / total * 100f).coerceIn(0f, 100f),
            highlightClipPercent = (high / total * 100f).coerceIn(0f, 100f),
        )
    }
}
