package com.hinnka.mycamera.gallery

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Inverse Tone-Curve "Film Stock Cloner".
 *
 * Extracts the tonal curve (luminance CDF / shadow-highlight tint split) and channel
 * balance of any reference photo and exports a reusable `.cube` 3D LUT file with zero
 * cloud calls or heavy ML models.
 */
object FilmStockLutCloner {

    data class LookSignature(
        val rCurve: FloatArray,
        val gCurve: FloatArray,
        val bCurve: FloatArray,
        val shadowTint: FloatArray,    // R, G, B delta
        val highlightTint: FloatArray, // R, G, B delta
    )

    fun extractSignature(reference: Bitmap): LookSignature {
        if (reference.isRecycled || reference.width <= 0 || reference.height <= 0) {
            val id = FloatArray(256) { it / 255f }
            return LookSignature(id, id.copyOf(), id.copyOf(), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f))
        }
        val safe = if (reference.config == Bitmap.Config.HARDWARE) {
            reference.copy(Bitmap.Config.ARGB_8888, false) ?: run {
                val id = FloatArray(256) { it / 255f }
                return LookSignature(id, id.copyOf(), id.copyOf(), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f))
            }
        } else {
            reference
        }
        val scaled = if (safe.width > 256 || safe.height > 256) {
            val ratio = 256f / maxOf(safe.width, safe.height)
            Bitmap.createScaledBitmap(
                safe,
                (safe.width * ratio).roundToInt().coerceAtLeast(16),
                (safe.height * ratio).roundToInt().coerceAtLeast(16),
                true,
            )
        } else {
            safe
        }

        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        val rHist = IntArray(256)
        val gHist = IntArray(256)
        val bHist = IntArray(256)
        var shR = 0.0; var shG = 0.0; var shB = 0.0; var shN = 0
        var hiR = 0.0; var hiG = 0.0; var hiB = 0.0; var hiN = 0

        for (c in pixels) {
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            rHist[r]++
            gHist[g]++
            bHist[b]++
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            if (luma < 64f) {
                shR += r - luma; shG += g - luma; shB += b - luma; shN++
            } else if (luma > 192f) {
                hiR += r - luma; hiG += g - luma; hiB += b - luma; hiN++
            }
        }

        val total = pixels.size.coerceAtLeast(1).toFloat()
        fun buildCurve(hist: IntArray): FloatArray {
            val curve = FloatArray(256)
            var acc = 0
            for (i in 0..255) {
                acc += hist[i]
                val cdf = acc / total
                // Gentle blend between identity and CDF so cloned looks stay natural
                curve[i] = (i / 255f) * 0.55f + cdf * 0.45f
            }
            return curve
        }

        val shadowTint = if (shN > 0) {
            floatArrayOf((shR / shN / 255.0).toFloat(), (shG / shN / 255.0).toFloat(), (shB / shN / 255.0).toFloat())
        } else {
            floatArrayOf(0f, 0f, 0f)
        }
        val highlightTint = if (hiN > 0) {
            floatArrayOf((hiR / hiN / 255.0).toFloat(), (hiG / hiN / 255.0).toFloat(), (hiB / hiN / 255.0).toFloat())
        } else {
            floatArrayOf(0f, 0f, 0f)
        }

        if (scaled !== safe && !scaled.isRecycled) scaled.recycle()
        if (safe !== reference && !safe.isRecycled) safe.recycle()

        return LookSignature(buildCurve(rHist), buildCurve(gHist), buildCurve(bHist), shadowTint, highlightTint)
    }

    /**
     * Generates a standard `.cube` 3D LUT file (`lutSize` 17..33) ready for import into presets.
     */
    fun exportCubeLut(
        signature: LookSignature,
        outputFile: File,
        title: String = "Scam Cloned Film Look",
        lutSize: Int = 17,
    ): File {
        val size = lutSize.coerceIn(9, 33)
        outputFile.parentFile?.mkdirs()
        outputFile.bufferedWriter().use { out ->
            out.appendLine("TITLE \"$title\"")
            out.appendLine("LUT_3D_SIZE $size")
            out.appendLine("DOMAIN_MIN 0.0 0.0 0.0")
            out.appendLine("DOMAIN_MAX 1.0 1.0 1.0")

            val maxIdx = (size - 1).toFloat()
            for (bi in 0 until size) {
                val bIn = bi / maxIdx
                for (gi in 0 until size) {
                    val gIn = gi / maxIdx
                    for (ri in 0 until size) {
                        val rIn = ri / maxIdx
                        val luma = 0.299f * rIn + 0.587f * gIn + 0.114f * bIn
                        val shW = (1f - luma).coerceIn(0f, 1f) * 0.35f
                        val hiW = luma.coerceIn(0f, 1f) * 0.35f

                        val rOut = (signature.rCurve[(rIn * 255f).roundToInt().coerceIn(0, 255)] +
                            signature.shadowTint[0] * shW + signature.highlightTint[0] * hiW).coerceIn(0f, 1f)
                        val gOut = (signature.gCurve[(gIn * 255f).roundToInt().coerceIn(0, 255)] +
                            signature.shadowTint[1] * shW + signature.highlightTint[1] * hiW).coerceIn(0f, 1f)
                        val bOut = (signature.bCurve[(bIn * 255f).roundToInt().coerceIn(0, 255)] +
                            signature.shadowTint[2] * shW + signature.highlightTint[2] * hiW).coerceIn(0f, 1f)

                        out.appendLine(String.format(Locale.US, "%.6f %.6f %.6f", rOut, gOut, bOut))
                    }
                }
            }
        }
        return outputFile
    }
}
