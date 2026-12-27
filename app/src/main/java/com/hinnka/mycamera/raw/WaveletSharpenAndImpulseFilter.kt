package com.hinnka.mycamera.raw

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * RawTherapee-inspired 3-scale à trous wavelet detail sharpener + impulse (hot-pixel) filter.
 * Boosts fine micro-texture and medium structure independently with noise gating, producing
 * crisp detail without unsharp-mask halos or amplified shadow grain.
 */
object WaveletSharpenAndImpulseFilter {

    data class Params(
        val fineDetail: Float = 0.45f,
        val mediumDetail: Float = 0.25f,
        val noiseThreshold: Float = 0.025f,
        val impulseStrength: Float = 0.65f,
    )

    /**
     * Removes isolated hot/dead salt-and-pepper pixels using a fast 3×3 neighborhood outlier test.
     * Leaves real sharp edges intact.
     */
    fun removeImpulseNoise(source: Bitmap, strength: Float = 0.65f): Bitmap {
        val w = source.width
        val h = source.height
        val s = strength.coerceIn(0f, 1f)
        if (w < 3 || h < 3 || s <= 0.01f || source.isRecycled) return source

        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = src.copyOf()
        val threshold = ((1f - s) * 65f + 18f).toInt()

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val cr = Color.red(c); val cg = Color.green(c); val cb = Color.blue(c)
                val lC = (cr * 77 + cg * 150 + cb * 29) shr 8

                // Compare against 4-connected neighbors for speed and edge preservation
                val n1 = src[idx - 1]; val n2 = src[idx + 1]
                val n3 = src[idx - w]; val n4 = src[idx + w]
                val l1 = (Color.red(n1) * 77 + Color.green(n1) * 150 + Color.blue(n1) * 29) shr 8
                val l2 = (Color.red(n2) * 77 + Color.green(n2) * 150 + Color.blue(n2) * 29) shr 8
                val l3 = (Color.red(n3) * 77 + Color.green(n3) * 150 + Color.blue(n3) * 29) shr 8
                val l4 = (Color.red(n4) * 77 + Color.green(n4) * 150 + Color.blue(n4) * 29) shr 8
                val maxN = maxOf(maxOf(l1, l2), maxOf(l3, l4))
                val minN = minOf(minOf(l1, l2), minOf(l3, l4))

                if (lC - maxN > threshold || minN - lC > threshold) {
                    val avgR = (Color.red(n1) + Color.red(n2) + Color.red(n3) + Color.red(n4)) shr 2
                    val avgG = (Color.green(n1) + Color.green(n2) + Color.green(n3) + Color.green(n4)) shr 2
                    val avgB = (Color.blue(n1) + Color.blue(n2) + Color.blue(n3) + Color.blue(n4)) shr 2
                    out[idx] = Color.argb(Color.alpha(c), avgR, avgG, avgB)
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Separable 5-tap B-spline blur [1, 4, 6, 4, 1]/16 with step dilation [step] (à trous wavelet).
     */
    private fun boxSmoothATrous(luma: FloatArray, w: Int, h: Int, step: Int): FloatArray {
        val temp = FloatArray(luma.size)
        val out = FloatArray(luma.size)
        val s2 = step * 2
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val c0 = luma[row + (x - s2).coerceIn(0, w - 1)]
                val c1 = luma[row + (x - step).coerceIn(0, w - 1)]
                val c2 = luma[row + x]
                val c3 = luma[row + (x + step).coerceIn(0, w - 1)]
                val c4 = luma[row + (x + s2).coerceIn(0, w - 1)]
                temp[row + x] = (c0 + 4f * c1 + 6f * c2 + 4f * c3 + c4) * 0.0625f
            }
        }
        for (y in 0 until h) {
            val ym2 = (y - s2).coerceIn(0, h - 1) * w
            val ym1 = (y - step).coerceIn(0, h - 1) * w
            val y0 = y * w
            val yp1 = (y + step).coerceIn(0, h - 1) * w
            val yp2 = (y + s2).coerceIn(0, h - 1) * w
            for (x in 0 until w) {
                out[y0 + x] = (temp[ym2 + x] + 4f * temp[ym1 + x] + 6f * temp[y0 + x] +
                    4f * temp[yp1 + x] + temp[yp2 + x]) * 0.0625f
            }
        }
        return out
    }

    fun apply(source: Bitmap, params: Params = Params()): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 8 || h < 8 || source.isRecycled) return source

        val cleaned = if (params.impulseStrength > 0.01f) {
            removeImpulseNoise(source, params.impulseStrength)
        } else source

        return try {
            val px = IntArray(w * h)
            cleaned.getPixels(px, 0, w, 0, 0, w, h)
            val luma0 = FloatArray(px.size) { i ->
                val c = px[i]
                (Color.red(c) * 0.2126f + Color.green(c) * 0.7152f + Color.blue(c) * 0.0722f) / 255f
            }
            val luma1 = boxSmoothATrous(luma0, w, h, step = 1)
            val luma2 = boxSmoothATrous(luma1, w, h, step = 2)

            val fine = params.fineDetail.coerceIn(0f, 1.5f)
            val med = params.mediumDetail.coerceIn(0f, 1.2f)
            val thr = params.noiseThreshold.coerceIn(0f, 0.2f)
            val out = IntArray(px.size)

            for (i in px.indices) {
                val dFine = luma0[i] - luma1[i]
                val dMed = luma1[i] - luma2[i]
                val gFine = if (abs(dFine) > thr) dFine * fine else 0f
                val gMed = if (abs(dMed) > thr) dMed * med else 0f
                // Soft clamp prevents white/black halo rings on extreme high-contrast edges.
                val deltaPx = ((gFine + gMed).coerceIn(-0.18f, 0.18f) * 255f).toInt()
                val c = px[i]
                out[i] = Color.argb(
                    Color.alpha(c),
                    (Color.red(c) + deltaPx).coerceIn(0, 255),
                    (Color.green(c) + deltaPx).coerceIn(0, 255),
                    (Color.blue(c) + deltaPx).coerceIn(0, 255),
                )
            }
            Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        } finally {
            if (cleaned !== source && !cleaned.isRecycled) cleaned.recycle()
        }
    }
}
