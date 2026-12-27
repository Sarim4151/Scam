package com.hinnka.mycamera.lut

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Imports RawTherapee / Film Simulation `.png` HaldCLUT images and converts them safely into
 * standard `.cube` 3D LUT files (downsampled cleanly to 33³ for fast mobile GPU playback).
 */
object HaldClutImporter {

    private const val TARGET_CUBE_DIM = 33

    fun convertPngToCube(pngFile: File, outputCubeFile: File, title: String = pngFile.nameWithoutExtension): Boolean {
        if (!pngFile.isFile || pngFile.length() <= 0L) return false
        var bmp: Bitmap? = null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
                inPremultiplied = false
            }
            bmp = BitmapFactory.decodeFile(pngFile.absolutePath, opts) ?: return false
            val w = bmp.width
            val h = bmp.height
            if (w != h || w < 64) return false

            // Hald level L satisfies side = L^3, totalPixels = L^6 => dim = L^2 = cbrt(side)^2
            val level = Math.cbrt(w.toDouble()).roundToInt()
            val haldDim = level * level
            if (haldDim * haldDim * haldDim != w * h || haldDim < 8) return false

            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            outputCubeFile.parentFile?.mkdirs()

            BufferedWriter(FileWriter(outputCubeFile, false)).use { writer ->
                writer.write("TITLE \"${title.replace("\"", "'")}\"\n")
                writer.write("LUT_3D_SIZE $TARGET_CUBE_DIM\n")
                writer.write("DOMAIN_MIN 0.0 0.0 0.0\n")
                writer.write("DOMAIN_MAX 1.0 1.0 1.0\n")

                val scale = (haldDim - 1).toFloat() / (TARGET_CUBE_DIM - 1).toFloat()
                for (bi in 0 until TARGET_CUBE_DIM) {
                    val b = (bi * scale).roundToInt().coerceIn(0, haldDim - 1)
                    // Match L x L tiled square layout used by BakedLutExporter / LutConverter.
                    val squareX = b % level
                    val squareY = b / level
                    for (gi in 0 until TARGET_CUBE_DIM) {
                        val g = (gi * scale).roundToInt().coerceIn(0, haldDim - 1)
                        val py = squareY * haldDim + g
                        for (ri in 0 until TARGET_CUBE_DIM) {
                            val r = (ri * scale).roundToInt().coerceIn(0, haldDim - 1)
                            val pxCoord = squareX * haldDim + r
                            val linIdx = py * w + pxCoord
                            if (linIdx in px.indices) {
                                val c = px[linIdx]
                                writer.write(
                                    String.format(
                                        Locale.US,
                                        "%.6f %.6f %.6f\n",
                                        Color.red(c) / 255f,
                                        Color.green(c) / 255f,
                                        Color.blue(c) / 255f,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            true
        } catch (_: Throwable) {
            runCatching { outputCubeFile.delete() }
            false
        } finally {
            bmp?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    /** Utility check verifying a PNG has valid square HaldCLUT dimensions. */
    fun isValidHaldSize(width: Int, height: Int): Boolean {
        if (width != height || width < 64) return false
        val root = sqrt(width.toDouble())
        val level = Math.cbrt(width.toDouble()).roundToInt()
        return level >= 4 && level * level * level == width && root > 0.0
    }
}
