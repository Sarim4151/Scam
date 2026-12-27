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
        val size = gridSize.coerceAtLeast(3)
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return FloatArray(size * size)
        val safe = if (bmp.config == Bitmap.Config.HARDWARE) {
            bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return FloatArray(size * size)
        } else {
            bmp
        }
        val scaled = Bitmap.createScaledBitmap(safe, size, size, true)
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)
        if (scaled !== safe && !scaled.isRecycled) scaled.recycle()
        if (safe !== bmp && !safe.isRecycled) safe.recycle()

        val luma = FloatArray(size * size)
        for (i in pixels.indices) {
            val c = pixels[i]
            luma[i] = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
        }

        val edges = FloatArray(size * size)
        for (y in 1 until size - 1) {
            for (x in 1 until size - 1) {
                val gx = abs(luma[y * size + (x + 1)] - luma[y * size + (x - 1)])
                val gy = abs(luma[(y + 1) * size + x] - luma[(y - 1) * size + x])
                edges[y * size + x] = (gx + gy).coerceIn(0f, 1f)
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
