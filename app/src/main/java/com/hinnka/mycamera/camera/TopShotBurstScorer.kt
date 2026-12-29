package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import com.hinnka.mycamera.nativebridge.RustImageEngine
import kotlin.math.abs

/**
 * GCam `smartcapture`-inspired Top Shot / Best-Take burst frame ranker.
 * Scores each frame using fast Rust Laplacian sharpness, exposure well-balancedness,
 * and optional face/eyes-open confidence hints.
 */
object TopShotBurstScorer {

    data class FrameScore(
        val index: Int,
        val totalScore: Float,
        val sharpness: Float,
        val exposureScore: Float,
    )

    fun pickBestFrameIndex(
        frames: List<Bitmap>,
        faceQualityBonus: List<Float>? = null,
    ): Int {
        if (frames.size <= 1) return 0
        return rankFrames(frames, faceQualityBonus).firstOrNull()?.index ?: 0
    }

    fun rankFrames(
        frames: List<Bitmap>,
        faceQualityBonus: List<Float>? = null,
    ): List<FrameScore> {
        if (frames.isEmpty()) return emptyList()
        val raw = frames.mapIndexed { idx, bmp ->
            if (bmp.isRecycled || bmp.width < 8 || bmp.height < 8) {
                return@mapIndexed FrameScore(idx, 0f, 0f, 0f)
            }
            val thumb = if (bmp.width > 320 || bmp.height > 320) {
                val scale = 320f / maxOf(bmp.width, bmp.height).toFloat()
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(8),
                    (bmp.height * scale).toInt().coerceAtLeast(8),
                    true,
                )
            } else {
                bmp
            }
            try {
                val w = thumb.width
                val h = thumb.height
                val px = IntArray(w * h)
                thumb.getPixels(px, 0, w, 0, 0, w, h)
                val sharp = RustImageEngine.laplacianSharpness(px, w, h) ?: fallbackSharpness(px, w, h)
                var sumL = 0.0
                var clip = 0
                for (c in px) {
                    val y = (0.299f * ((c shr 16) and 0xFF) +
                        0.587f * ((c shr 8) and 0xFF) +
                        0.114f * (c and 0xFF)) / 255f
                    sumL += y
                    if (y < 0.02f || y > 0.98f) clip++
                }
                val mean = (sumL / px.size.coerceAtLeast(1)).toFloat()
                val clipRatio = clip.toFloat() / px.size.coerceAtLeast(1)
                val exposureScore = (1f - abs(mean - 0.46f) * 1.4f - clipRatio * 1.2f).coerceIn(0f, 1f)
                val bonus = faceQualityBonus?.getOrNull(idx)?.coerceIn(0f, 1f) ?: 0f
                val total = sharp * 0.65f + exposureScore * 25f + bonus * 20f
                FrameScore(idx, total, sharp, exposureScore)
            } finally {
                if (thumb !== bmp && !thumb.isRecycled) thumb.recycle()
            }
        }
        return raw.sortedByDescending { it.totalScore }
    }

    private fun fallbackSharpness(px: IntArray, w: Int, h: Int): Float {
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        fun luma(c: Int): Float = 0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)
        for (y in 1 until h - 1 step 2) {
            val row = y * w
            for (x in 1 until w - 1 step 2) {
                val c = luma(px[row + x])
                val lap = 4f * c - luma(px[row + x - 1]) - luma(px[row + x + 1]) -
                    luma(px[row - w + x]) - luma(px[row + w + x])
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count <= 0) return 0f
        val mean = sum / count
        return (sumSq / count - mean * mean).coerceAtLeast(0.0).toFloat()
    }
}
