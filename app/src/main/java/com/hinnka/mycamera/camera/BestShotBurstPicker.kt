package com.hinnka.mycamera.camera

import android.hardware.camera2.params.Face
import kotlin.math.abs

/**
 * On-device Best-Shot Burst Picker & Framing Coach:
 * - Scores burst frames using Laplacian sharpness + midtone balance + hardware Face confidence
 * - Emits non-intrusive Framing Coach hints (Level Horizon, Backlit Warning, Highlight Clip).
 */
object BestShotBurstPicker {
    data class FrameScore(
        val index: Int,
        val sharpness: Float,
        val exposureBalance: Float,
        val faceBonus: Float,
        val totalScore: Float,
    )

    fun scoreLumaPlane(
        luma: FloatArray,
        width: Int,
        height: Int,
        faces: Array<Face>? = null,
        index: Int = 0,
    ): FrameScore {
        if (width < 4 || height < 4 || luma.size < width * height) {
            return FrameScore(index, 0f, 0f, 0f, 0f)
        }
        var lapSum = 0.0
        var lumaSum = 0.0
        var clippedCount = 0
        var count = 0

        for (y in 2 until height - 2 step 4) {
            val row = y * width
            for (x in 2 until width - 2 step 4) {
                val c = luma[row + x]
                val lap = 4f * c - luma[row + x - 1] - luma[row + x + 1] - luma[(y - 1) * width + x] - luma[(y + 1) * width + x]
                lapSum += abs(lap)
                lumaSum += c
                if (c > 0.96f) clippedCount++
                count++
            }
        }
        val sharpness = if (count > 0) (lapSum / count).toFloat() else 0f
        val meanY = if (count > 0) (lumaSum / count).toFloat() else 0.5f
        val clipFrac = if (count > 0) clippedCount.toFloat() / count else 0f
        val exposureBalance = (1f - abs(meanY - 0.42f) * 1.8f - clipFrac * 2.5f).coerceIn(0f, 1f)
        val faceBonus = (faces?.maxOfOrNull { it.score } ?: 0) / 100f * 0.25f
        val total = sharpness * 2.0f + exposureBalance * 0.6f + faceBonus
        return FrameScore(index, sharpness, exposureBalance, faceBonus, total)
    }

    fun pickBestIndex(scores: List<FrameScore>): Int =
        scores.maxByOrNull { it.totalScore }?.index ?: 0

    fun framingHint(
        rollDegrees: Float,
        highlightClip: Boolean,
        shadowClip: Boolean,
        hasFace: Boolean,
    ): String? = when {
        abs(rollDegrees) in 1.2f..3.0f -> "Almost level"
        highlightClip && hasFace -> "Backlit: tap face or enable HDR+"
        highlightClip -> "Highlights clipping"
        shadowClip -> "Low light: hold steady"
        else -> null
    }
}
