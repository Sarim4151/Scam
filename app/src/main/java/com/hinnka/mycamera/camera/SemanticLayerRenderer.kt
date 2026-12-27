package com.hinnka.mycamera.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Semantic layer-aware photo finishing (skin, sky, foliage, and subject detail) using
 * 4-neighbor (L/R/U/D) filtering and single-pass clarity blending without stacking halos.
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
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return source
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(src.size)
        val hasMask = subjectMask != null && maskWidth > 0 && maskHeight > 0 && subjectMask.size >= maskWidth * maskHeight

        for (y in 0 until h) {
            val row = y * w
            val rowU = (y - 1).coerceAtLeast(0) * w
            val rowD = (y + 1).coerceAtMost(h - 1) * w
            val my = if (hasMask) (y * maskHeight / h).coerceIn(0, maskHeight - 1) else 0
            for (x in 0 until w) {
                val idx = row + x
                val c = src[idx]
                var r = Color.red(c) / 255f
                var g = Color.green(c) / 255f
                var b = Color.blue(c) / 255f

                val pL = src[row + (x - 1).coerceAtLeast(0)]
                val pR = src[row + (x + 1).coerceAtMost(w - 1)]
                val pU = src[rowU + x]
                val pD = src[rowD + x]
                val avgR = (Color.red(pL) + Color.red(pR) + Color.red(pU) + Color.red(pD)) * 0.25f / 255f
                val avgG = (Color.green(pL) + Color.green(pR) + Color.green(pU) + Color.green(pD)) * 0.25f / 255f
                val avgB = (Color.blue(pL) + Color.blue(pR) + Color.blue(pU) + Color.blue(pD)) * 0.25f / 255f

                val isSky = y < h * 0.6f && b > r + 0.08f && b > g
                val isFoliage = g > r + 0.04f && g > b + 0.03f
                val isSkin = r > g && g > b && (r - g) in 0.04f..0.32f && r > 0.25f

                if (isSky && params.skyDenoise > 0f && abs(b - avgB) < 0.06f) {
                    val k = params.skyDenoise.coerceIn(0f, 0.6f)
                    r = r * (1f - k) + avgR * k
                    g = g * (1f - k) + avgG * k
                    b = b * (1f - k) + avgB * k
                }
                val foliageBoost = if (isFoliage) params.foliageClarity.coerceIn(0f, 0.5f) else 0f
                val subjectBoost = if (hasMask && !(isSkin && params.skinProtect > 0.5f)) {
                    val mx = (x * maskWidth / w).coerceIn(0, maskWidth - 1)
                    val mw = subjectMask!![my * maskWidth + mx].coerceIn(0f, 1f)
                    if (mw > 0.35f) params.subjectMicroContrast.coerceIn(0f, 0.5f) * mw else 0f
                } else 0f
                val boost = maxOf(foliageBoost, subjectBoost)
                if (boost > 0f) {
                    r += (r - avgR) * boost
                    g += (g - avgG) * boost
                    b += (b - avgB) * boost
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
