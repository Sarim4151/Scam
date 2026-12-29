package com.hinnka.mycamera.preview

import android.content.Context
import com.hinnka.mycamera.utils.PLog

/**
 * Loader and capability check for the GLSL ES 3.10 bilateral denoise compute shader
 * (`assets/shaders/bilateral_denoise_cs.glsl`).
 */
object GpuComputeDenoiseShader {
    private const val TAG = "GpuComputeDenoise"
    const val ASSET_PATH = "shaders/bilateral_denoise_cs.glsl"

    fun isComputeSupported(glEsVersionMajor: Int, glEsVersionMinor: Int): Boolean =
        glEsVersionMajor > 3 || (glEsVersionMajor == 3 && glEsVersionMinor >= 1)

    fun loadSource(context: Context): String? = runCatching {
        context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
    }.onFailure {
        PLog.w(TAG, "Unable to load compute shader $ASSET_PATH: ${it.message}")
    }.getOrNull()
}
