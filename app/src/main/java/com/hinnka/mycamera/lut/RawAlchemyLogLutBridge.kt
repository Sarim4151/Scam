package com.hinnka.mycamera.lut

import kotlin.math.log10
import kotlin.math.pow

/**
 * Raw-Alchemy inspired color-pipeline bridge enabling video Log `.cube` LUTs
 * (S-Log3, F-Log2, C-Log, V-Log, LogC3) to be applied accurately to linear RAW
 * photos without severe tonal or hue shifts.
 */
object RawAlchemyLogLutBridge {

    enum class VideoLogSpace(val label: String) {
        LINEAR("Linear (Bypass)"),
        S_LOG3("Sony S-Log3"),
        F_LOG2("Fujifilm F-Log2"),
        C_LOG("Canon C-Log"),
        V_LOG("Panasonic V-Log"),
        LOG_C3("ARRI LogC3"),
    }

    /** Encodes a single scene-linear channel `[0..∞)` into the target video Log curve `[0..1]`. */
    fun encodeLinear(v: Float, space: VideoLogSpace): Float {
        if (!v.isFinite()) return 0f
        val x = v.coerceAtLeast(0f)
        return when (space) {
            VideoLogSpace.LINEAR -> x.coerceIn(0f, 1f)
            VideoLogSpace.S_LOG3 -> {
                if (x >= 0.01125000f) {
                    ((420.0 + log10((x + 0.01) / (0.18 + 0.01)) * 261.5) / 1023.0).toFloat()
                } else {
                    ((x * (171.2102946929 - 95.0) / 0.01125 + 95.0) / 1023.0).toFloat()
                }
            }
            VideoLogSpace.F_LOG2 -> {
                val a = 5.555556
                val b = 0.064829
                val c = 0.245281
                val d = 0.384316
                val e = 8.799461
                val f = 0.092864
                if (x >= 0.000889f) (c * log10(a * x + b) + d).toFloat() else (e * x + f).toFloat()
            }
            VideoLogSpace.C_LOG -> {
                (0.529136 * log10(10.1596 * x + 1.0) + 0.0730597).toFloat()
            }
            VideoLogSpace.V_LOG -> {
                if (x < 0.01f) (5.6 * x + 0.125).toFloat() else (0.241514 * log10(x + 0.00873) + 0.598206).toFloat()
            }
            VideoLogSpace.LOG_C3 -> {
                if (x > 0.010591f) (0.247190 * log10(5.555556 * x + 0.052272) + 0.385537).toFloat() else (5.367655 * x + 0.092809).toFloat()
            }
        }.coerceIn(0f, 1f)
    }

    /** Decodes a video Log value `[0..1]` back to scene-linear light `[0..∞)`. */
    fun decodeToLinear(v: Float, space: VideoLogSpace): Float {
        if (!v.isFinite()) return 0f
        val y = v.coerceIn(0f, 1f)
        return when (space) {
            VideoLogSpace.LINEAR -> y
            VideoLogSpace.S_LOG3 -> {
                if (y >= 171.2102946929f / 1023f) {
                    (10.0.pow((y * 1023.0 - 420.0) / 261.5) * (0.18 + 0.01) - 0.01).toFloat()
                } else {
                    ((y * 1023.0 - 95.0) * 0.01125 / (171.2102946929 - 95.0)).toFloat()
                }
            }
            VideoLogSpace.F_LOG2 -> {
                val a = 5.555556
                val b = 0.064829
                val c = 0.245281
                val d = 0.384316
                val e = 8.799461
                val f = 0.092864
                if (y >= 0.10068668537f) ((10.0.pow((y - d) / c) - b) / a).toFloat() else ((y - f) / e).toFloat()
            }
            VideoLogSpace.C_LOG -> {
                ((10.0.pow((y - 0.0730597) / 0.529136) - 1.0) / 10.1596).toFloat()
            }
            VideoLogSpace.V_LOG -> {
                if (y < 0.181f) ((y - 0.125) / 5.6).toFloat() else (10.0.pow((y - 0.598206) / 0.241514) - 0.00873).toFloat()
            }
            VideoLogSpace.LOG_C3 -> {
                if (y > 0.1496582f) ((10.0.pow((y - 0.385537) / 0.247190) - 0.052272) / 5.555556).toFloat() else ((y - 0.092809) / 5.367655).toFloat()
            }
        }.coerceAtLeast(0f)
    }

    /**
     * Remaps a scene-linear RGB pixel through a video Log curve space for LUT lookup.
     */
    fun encodeRgb(rgb: FloatArray, space: VideoLogSpace, out: FloatArray = FloatArray(3)): FloatArray {
        out[0] = encodeLinear(rgb[0], space)
        out[1] = encodeLinear(rgb[1], space)
        out[2] = encodeLinear(rgb[2], space)
        return out
    }
}
