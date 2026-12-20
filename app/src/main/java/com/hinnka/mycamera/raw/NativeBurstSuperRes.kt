package com.hinnka.mycamera.raw

import com.hinnka.mycamera.utils.PLog

/**
 * JNI bridge to C++ OpenMP sub-pixel block alignment & Poisson-Gaussian robust merge
 * inside `my-native-lib`.
 */
object NativeBurstSuperRes {
    private const val TAG = "NativeBurstSuperRes"

    init {
        runCatching { System.loadLibrary("my-native-lib") }
            .onFailure { PLog.w(TAG, "my-native-lib load skipped: ${it.message}") }
    }

    @JvmStatic
    external fun alignAndMergeNative(
        refFrame: FloatArray,
        altFrames: Array<FloatArray>,
        width: Int,
        height: Int,
        noiseAlpha: Float,
        noiseBeta: Float,
        outMerged: FloatArray,
    ): Boolean

    fun mergeSafe(
        refFrame: FloatArray,
        altFrames: Array<FloatArray>,
        width: Int,
        height: Int,
        noiseAlpha: Float,
        noiseBeta: Float,
    ): FloatArray? {
        if (altFrames.isEmpty()) return refFrame
        val out = FloatArray(refFrame.size)
        return runCatching {
            if (alignAndMergeNative(refFrame, altFrames, width, height, noiseAlpha, noiseBeta, out)) {
                out
            } else {
                null
            }
        }.getOrNull()
    }
}
