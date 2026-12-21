package com.hinnka.mycamera.lut

import android.content.Context
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.utils.PLog
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow

/**
 * 1-Tap `.cube` 3D LUT Exporter: evaluates the active Rendering Engine + Color Balance RGB
 * across a 33x33x33 identity lattice and writes a standard `.cube` file to
 * `/sdcard/Download/Scam_LUTs/`.
 */
object RecipeLutExporter {
    private const val TAG = "RecipeLutExporter"
    private const val LUT_SIZE = 33

    fun exportCubeLut(
        context: Context,
        engine: RawRenderingEngine,
        cb: ColorBalanceRgbParams,
        namePrefix: String = "Scam_${engine.name}",
    ): File? = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = namePrefix.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "${safeName}_${stamp}.cube"
        val cubeText = buildString(LUT_SIZE * LUT_SIZE * LUT_SIZE * 28) {
            append("TITLE \"$safeName\"\n")
            append("LUT_3D_SIZE $LUT_SIZE\n")
            append("DOMAIN_MIN 0.0 0.0 0.0\n")
            append("DOMAIN_MAX 1.0 1.0 1.0\n")
            val denom = (LUT_SIZE - 1).toFloat()
            for (bIdx in 0 until LUT_SIZE) {
                for (gIdx in 0 until LUT_SIZE) {
                    for (rIdx in 0 until LUT_SIZE) {
                        var r = (rIdx / denom).pow(2.2f)
                        var g = (gIdx / denom).pow(2.2f)
                        var b = (bIdx / denom).pow(2.2f)

                        if (cb.enabled) {
                            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceAtLeast(1e-5f)
                            val wS = (1f - y / (y + 0.18f)).coerceIn(0f, 1f).pow(1.6f)
                            val wH = (y / (y + 0.45f)).coerceIn(0f, 1f).pow(1.6f)
                            val wM = (1f - wS - wH).coerceIn(0f, 1f)
                            r = (r + (cb.shadowTintR * wS + cb.midtoneTintR * wM + cb.highlightTintR * wH) * y * 0.45f).coerceAtLeast(0f)
                            g = (g + (cb.shadowTintG * wS + cb.midtoneTintG * wM + cb.highlightTintG * wH) * y * 0.45f).coerceAtLeast(0f)
                            b = (b + (cb.shadowTintB * wS + cb.midtoneTintB * wM + cb.highlightTintB * wH) * y * 0.45f).coerceAtLeast(0f)
                            val yn = 0.2126f * r + 0.7152f * g + 0.0722f * b
                            val sat = 1f + cb.saturation * 0.45f
                            r = (yn + (r - yn) * sat).coerceAtLeast(0f)
                            g = (yn + (g - yn) * sat).coerceAtLeast(0f)
                            b = (yn + (b - yn) * sat).coerceAtLeast(0f)
                        }

                        if (engine == RawRenderingEngine.SilverMonochrome) {
                            val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
                            r = y; g = y; b = y
                        }

                        val er = r.coerceIn(0f, 1f).pow(1f / 2.2f)
                        val eg = g.coerceIn(0f, 1f).pow(1f / 2.2f)
                        val eb = b.coerceIn(0f, 1f).pow(1f / 2.2f)
                        append(String.format(Locale.US, "%.6f %.6f %.6f\n", er, eg, eb))
                    }
                }
            }
        }
        val publicPath = com.hinnka.mycamera.utils.PublicExportHelper.saveTextToDownloads(
            context = context,
            subDir = com.hinnka.mycamera.utils.PublicExportHelper.LUTS_SUBDIR,
            fileName = fileName,
            content = cubeText,
        )
        val file = File(publicPath ?: File(context.cacheDir, fileName).absolutePath)
        if (publicPath == null) {
            BufferedWriter(FileWriter(file)).use { it.write(cubeText) }
        }
        PLog.i(TAG, "Exported .cube LUT to ${publicPath ?: file.absolutePath}")
        file
    }.onFailure { err ->
        PLog.e(TAG, "Failed to export .cube LUT", err)
    }.getOrNull()
}
