package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Semantic layer-aware photo finishing (skin, sky, foliage, and subject detail) without
 * requiring extra model RAM. Uses foreground masks when provided, plus gentle color-region
 * heuristics to protect skin texture, clean sky gradients, and boost foliage crispness.
 */
object SemanticLayerRenderer {

    data class Params(
        val skyDenoise: Float = 0.25f,
        val foliageClarity: Float = 0.20f,
        val skinProtect: Float = 0.85f,
        val subjectMicroContrast: Float = 0.18f,
    )

    fun apply(
        source: Bitmap,
        params: Params = Params(),
        subjectMask: FloatArray? = null,
        maskWidth: Int = 0,
        maskHeight: Int = 0,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(src.size)
        val hasMask = subjectMask != null && maskWidth > 0 && maskHeight > 0 && subjectMask.size >= maskWidth * maskHeight

        for (y in 0 until h) {
            val row = y * w
            val my = if (hasMask) (y * maskHeight / h).coerceIn(0, maskHeight - 1) else 0
            for (x in 0 until w) {
                val idx = row + x
                val c = src[idx]
                var r = Color.red(c) / 255f
                var g = Color.green(c) / 255f
                var b = Color.blue(c) / 255f

                // Neighbor average for gentle local contrast / sky smoothing
                val nIdxL = row + (x - 1).coerceAtLeast(0)
                val nIdxR = row + (x + 1).coerceAtMost(w - 1)
                val avgR = (Color.red(src[nIdxL]) + Color.red(src[nIdxR])) * 0.5f / 255f
                val avgG = (Color.green(src[nIdxL]) + Color.green(src[nIdxR])) * 0.5f / 255f
                val avgB = (Color.blue(src[nIdxL]) + Color.blue(src[nIdxR])) * 0.5f / 255f

                val isSky = y < h * 0.6f && b > r + 0.08f && b > g
                val isFoliage = g > r + 0.04f && g > b + 0.03f
                val isSkin = r > g && g > b && (r - g) in 0.04f..0.32f && r > 0.25f

                if (isSky && params.skyDenoise > 0f && abs(b - avgB) < 0.06f) {
                    val k = params.skyDenoise.coerceIn(0f, 0.6f)
                    r = r * (1f - k) + avgR * k
                    g = g * (1f - k) + avgG * k
                    b = b * (1f - k) + avgB * k
                }
                if (isFoliage && params.foliageClarity > 0f) {
                    val boost = params.foliageClarity.coerceIn(0f, 0.5f)
                    r += (r - avgR) * boost
                    g += (g - avgG) * boost
                    b += (b - avgB) * boost
                }
                if (hasMask && params.subjectMicroContrast > 0f && !(isSkin && params.skinProtect > 0.5f)) {
                    val mx = (x * maskWidth / w).coerceIn(0, maskWidth - 1)
                    val mw = subjectMask!![my * maskWidth + mx].coerceIn(0f, 1f)
                    if (mw > 0.35f) {
                        val boost = params.subjectMicroContrast * mw
                        r += (r - avgR) * boost
                        g += (g - avgG) * boost
                        b += (b - avgB) * boost
                    }
                }
                out[idx] = Color.argb(
                    Color.alpha(c),
                    (r * 255f + 0.5f).toInt().coerceIn(0, 255),
                    (g * 255f + 0.5f).toInt().coerceIn(0, 255),
                    (b * 255f + 0.5f).toInt().coerceIn(0, 255),
                )
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
