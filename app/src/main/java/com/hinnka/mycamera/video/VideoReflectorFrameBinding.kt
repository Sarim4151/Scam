package com.hinnka.mycamera.video

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Live Video Reflector frame binding (inspired by Dinesh's `VideoReflectorBinding` /
 * `VideoReflectorFrame`). Smoothly tracks subject region coordinates across video frames
 * using exponential damping so reflector light never jitters while recording.
 */
data class VideoReflectorFrame(
    val timestampNs: Long = 0L,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.45f,
    val halfWidth: Float = 0.35f,
    val halfHeight: Float = 0.40f,
    val confidence: Float = 0f,
)

class VideoReflectorFrameBinding(
    private val smoothing: Float = 0.22f,
) {
    private val _currentFrame = MutableStateFlow(VideoReflectorFrame())
    val currentFrame: StateFlow<VideoReflectorFrame> = _currentFrame.asStateFlow()

    @Volatile
    var enabled: Boolean = false
        private set

    fun setEnabled(enable: Boolean) {
        enabled = enable
        if (!enable) reset()
    }

    fun updateTrackedRegion(
        timestampNs: Long,
        centerX: Float,
        centerY: Float,
        halfWidth: Float,
        halfHeight: Float,
        confidence: Float,
    ) {
        if (!enabled || !centerX.isFinite() || !centerY.isFinite() ||
            !halfWidth.isFinite() || !halfHeight.isFinite() || !confidence.isFinite()
        ) return
        val a = smoothing.coerceIn(0.05f, 1f)
        _currentFrame.update { prev ->
            if (timestampNs > 0L && prev.timestampNs > 0L && timestampNs < prev.timestampNs) return@update prev
            if (prev.confidence <= 0.01f) {
                VideoReflectorFrame(
                    timestampNs = timestampNs,
                    centerX = centerX.coerceIn(0f, 1f),
                    centerY = centerY.coerceIn(0f, 1f),
                    halfWidth = halfWidth.coerceIn(0.05f, 1f),
                    halfHeight = halfHeight.coerceIn(0.05f, 1f),
                    confidence = confidence.coerceIn(0f, 1f),
                )
            } else {
                VideoReflectorFrame(
                    timestampNs = timestampNs,
                    centerX = prev.centerX + (centerX.coerceIn(0f, 1f) - prev.centerX) * a,
                    centerY = prev.centerY + (centerY.coerceIn(0f, 1f) - prev.centerY) * a,
                    halfWidth = prev.halfWidth + (halfWidth.coerceIn(0.05f, 1f) - prev.halfWidth) * a,
                    halfHeight = prev.halfHeight + (halfHeight.coerceIn(0.05f, 1f) - prev.halfHeight) * a,
                    confidence = prev.confidence + (confidence.coerceIn(0f, 1f) - prev.confidence) * a,
                )
            }
        }
    }

    fun reset() {
        _currentFrame.value = VideoReflectorFrame()
    }
}
