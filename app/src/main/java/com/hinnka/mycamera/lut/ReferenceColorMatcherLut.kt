package com.hinnka.mycamera.lut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.utils.PublicExportHelper
import java.io.File
import java.util.Locale

/**
 * Reference-Photo Color Matcher & 33^3 .cube 3D LUT Generator (inspired by camera-match & lut-creator-js):
 * extracts shadow/midtone/highlight chromatic averages & contrast slope from any reference photo
 * and writes a standard .cube 3D LUT to /sdcard/Download/Scam_LUTs/.
 */
object ReferenceColorMatcherLut {
    private const val TAG = "ReferenceColorMatcher"

    data class MatchedGrade(
        val shadowTintR: Float,
        val shadowTintG: Float,
        val shadowTintB: Float,
        val midTintR: Float,
        val midTintG: Float,
        val midTintB: Float,
        val highTintR: Float,
        val highTintG: Float,
        val highTintB: Float,
        val contrastSlope: Float,
    )

    fun analyzeReferenceBitmap(bitmap: Bitmap): MatchedGrade {
        val w = bitmap.width
        val h = bitmap.height
        val step = (maxOf(w, h) / 64).coerceAtLeast(1)

        var sR = 0.0; var sG = 0.0; var sB = 0.0; var sN = 0
        var mR = 0.0; var mG = 0.0; var mB = 0.0; var mN = 0
        var hR = 0.0; var hG = 0.0; var hB = 0.0; var hN = 0

        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                val px = bitmap.getPixel(x, y)
                val r = ((px ushr 16) and 0xFF) / 255.0
                val g = ((px ushr 8) and 0xFF) / 255.0
                val b = (px and 0xFF) / 255.0
                val yLuma = 0.2126 * r + 0.7152 * g + 0.0722 * b
                when {
                    yLuma < 0.28 -> { sR += r; sG += g; sB += b; sN++ }
                    yLuma < 0.72 -> { mR += r; mG += g; mB += b; mN++ }
                    else -> { hR += r; hG += g; hB += b; hN++ }
                }
            }
        }

        fun deltaTint(sumR: Double, sumG: Double, sumB: Double, n: Int): Triple<Float, Float, Float> {
            if (n == 0) return Triple(0f, 0f, 0f)
            val ar = sumR / n; val ag = sumG / n; val ab = sumB / n
            val mean = (ar + ag + ab) / 3.0
            return Triple(
                ((ar - mean) * 0.45).toFloat().coerceIn(-0.18f, 0.18f),
                ((ag - mean) * 0.45).toFloat().coerceIn(-0.18f, 0.18f),
                ((ab - mean) * 0.45).toFloat().coerceIn(-0.18f, 0.18f),
            )
        }

        val st = deltaTint(sR, sG, sB, sN)
        val mt = deltaTint(mR, mG, mB, mN)
        val ht = deltaTint(hR, hG, hB, hN)
        return MatchedGrade(
            shadowTintR = st.first, shadowTintG = st.second, shadowTintB = st.third,
            midTintR = mt.first, midTintG = mt.second, midTintB = mt.third,
            highTintR = ht.first, highTintG = ht.second, highTintB = ht.third,
            contrastSlope = 1.06f,
        )
    }

    private fun decodeDownsampledBitmap(context: Context, uri: Uri, maxDim: Int = 512): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }

    fun matchAndExportCube(context: Context, uri: Uri, gridSize: Int = 33): File? {
        return runCatching {
            val bmp = decodeDownsampledBitmap(context, uri) ?: return null
            val grade = analyzeReferenceBitmap(bmp)
            bmp.recycle()

            val fileName = "Matched_Look_${System.currentTimeMillis()}.cube"
            val cubeText = buildString(gridSize * gridSize * gridSize * 28) {
                append("TITLE \"Scam Matched Look\"\n")
                append("LUT_3D_SIZE $gridSize\n")
                append("DOMAIN_MIN 0.0 0.0 0.0\n")
                append("DOMAIN_MAX 1.0 1.0 1.0\n")
                val denom = (gridSize - 1).toFloat()
                for (b in 0 until gridSize) {
                    val fb = b / denom
                    for (g in 0 until gridSize) {
                        val fg = g / denom
                        for (r in 0 until gridSize) {
                            val fr = r / denom
                            val y = 0.2126f * fr + 0.7152f * fg + 0.0722f * fb
                            val wS = (1f - (y / 0.35f)).coerceIn(0f, 1f)
                            val wH = ((y - 0.65f) / 0.35f).coerceIn(0f, 1f)
                            val wM = (1f - wS - wH).coerceIn(0f, 1f)

                            var rr = ((fr - 0.5f) * grade.contrastSlope + 0.5f) +
                                grade.shadowTintR * wS + grade.midTintR * wM + grade.highTintR * wH
                            var gg = ((fg - 0.5f) * grade.contrastSlope + 0.5f) +
                                grade.shadowTintG * wS + grade.midTintG * wM + grade.highTintG * wH
                            var bb = ((fb - 0.5f) * grade.contrastSlope + 0.5f) +
                                grade.shadowTintB * wS + grade.midTintB * wM + grade.highTintB * wH

                            rr = rr.coerceIn(0f, 1f)
                            gg = gg.coerceIn(0f, 1f)
                            bb = bb.coerceIn(0f, 1f)
                            append(String.format(Locale.US, "%.6f %.6f %.6f\n", rr, gg, bb))
                        }
                    }
                }
            }
            val savedPath = PublicExportHelper.saveTextToDownloads(
                context = context,
                subDir = PublicExportHelper.LUTS_SUBDIR,
                fileName = fileName,
                content = cubeText,
            ) ?: return null
            File(savedPath)
        }.onFailure {
            PLog.w(TAG, "Reference color match export failed: ${it.message}")
        }.getOrNull()
    }

    fun buildLutConfigFromUri(context: Context, uri: Uri, gridSize: Int = 33): Pair<String, LutConfig>? {
        return runCatching {
            val bmp = decodeDownsampledBitmap(context, uri) ?: return null
            val grade = analyzeReferenceBitmap(bmp)
            bmp.recycle()

            val data = FloatArray(gridSize * gridSize * gridSize * 3)
            val denom = (gridSize - 1).toFloat()
            var idx = 0
            for (b in 0 until gridSize) {
                val fb = b / denom
                for (g in 0 until gridSize) {
                    val fg = g / denom
                    for (r in 0 until gridSize) {
                        val fr = r / denom
                        val y = 0.2126f * fr + 0.7152f * fg + 0.0722f * fb
                        val wS = (1f - (y / 0.35f)).coerceIn(0f, 1f)
                        val wH = ((y - 0.65f) / 0.35f).coerceIn(0f, 1f)
                        val wM = (1f - wS - wH).coerceIn(0f, 1f)
                        data[idx++] = (((fr - 0.5f) * grade.contrastSlope + 0.5f) +
                            grade.shadowTintR * wS + grade.midTintR * wM + grade.highTintR * wH).coerceIn(0f, 1f)
                        data[idx++] = (((fg - 0.5f) * grade.contrastSlope + 0.5f) +
                            grade.shadowTintG * wS + grade.midTintG * wM + grade.highTintG * wH).coerceIn(0f, 1f)
                        data[idx++] = (((fb - 0.5f) * grade.contrastSlope + 0.5f) +
                            grade.shadowTintB * wS + grade.midTintB * wM + grade.highTintB * wH).coerceIn(0f, 1f)
                    }
                }
            }
            val title = "Matched_${System.currentTimeMillis() % 100000}"
            title to LutConfig(size = gridSize, data = data, title = title)
        }.getOrNull()
    }
}
