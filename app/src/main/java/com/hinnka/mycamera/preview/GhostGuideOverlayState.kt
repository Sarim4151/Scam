package com.hinnka.mycamera.preview

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * "Ghost Guide" Re-Photography & Time-Lapse Alignment overlay state.
 *
 * Holds a reference photo URI/alpha and computes a fast center-grid edge-match
 * confidence score (0f..1f) comparing preview luminance edges against the reference.
 */
object GhostGuideOverlayState {

    data class Config(
        val enabled: Boolean = false,
        val referenceUri: String? = null,
        val opacity: Float = 0.35f,
        val edgeOnly: Boolean = false,
        val matchConfidence: Float = 0f,
    )

    private val _config = MutableStateFlow(Config())
    val config: StateFlow<Config> = _config.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _config.value = _config.value.copy(enabled = enabled)
    }

    fun setReference(uri: String?, opacity: Float = 0.35f) {
        _config.value = _config.value.copy(
            referenceUri = uri,
            opacity = opacity.coerceIn(0.05f, 0.85f),
            enabled = uri != null,
        )
    }

    fun setOpacity(opacity: Float) {
        _config.value = _config.value.copy(opacity = opacity.coerceIn(0.05f, 0.85f))
    }

    fun setEdgeOnly(edgeOnly: Boolean) {
        _config.value = _config.value.copy(edgeOnly = edgeOnly)
    }

    /**
     * Computes a lightweight normalized edge-similarity confidence score (0..1)
     * between two equal-sized or arbitrary small grayscale edge signatures.
     */
    fun computeEdgeSignature(bmp: Bitmap, gridSize: Int = 32): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bmp, gridSize, gridSize, true)
        val luma = FloatArray(gridSize * gridSize)
        for (y in 0 until gridSize) {
            for (x in 0 until gridSize) {
                val c = scaled.getPixel(x, y)
                luma[y * gridSize + x] = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
            }
        }
        if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()

        val edges = FloatArray(gridSize * gridSize)
        for (y in 1 until gridSize - 1) {
            for (x in 1 until gridSize - 1) {
                val gx = abs(luma[y * gridSize + (x + 1)] - luma[y * gridSize + (x - 1)])
                val gy = abs(luma[(y + 1) * gridSize + x] - luma[(y - 1) * gridSize + x])
                edges[y * gridSize + x] = (gx + gy).coerceIn(0f, 1f)
            }
        }
        return edges
    }

    fun compareSignatures(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var diffSum = 0f
        var energySum = 0f
        for (i in a.indices) {
            diffSum += abs(a[i] - b[i])
            energySum += maxOf(a[i], b[i])
        }
        val score = if (energySum > 1e-4f) 1f - (diffSum / (energySum * 1.4f)) else 0f
        val clamped = score.coerceIn(0f, 1f)
        _config.value = _config.value.copy(matchConfidence = clamped)
        return clamped
    }
}
