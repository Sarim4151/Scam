package com.hinnka.mycamera.camera

import android.content.Context
import android.graphics.Bitmap
import com.hinnka.mycamera.ml.OnnxEnhancementRunner
import com.hinnka.mycamera.utils.PLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Direct Bayer RAW denoiser bridge wired to the bundled offline `pmrid_bayer.onnx` model.
 * Keeps `assets/denoise/pmrid_bayer.onnx` actively usable on RAW-pipeline post-denoise
 * with RAM/thermal safety backoff via [DeviceCapabilityProfile].
 */
object BayerRawDenoiser {
    private const val TAG = "BayerRawDenoiser"
    const val MODEL_NAME = "pmrid_bayer.onnx"

    fun isAvailable(context: Context): Boolean =
        OnnxEnhancementRunner.isModelAvailable(context, MODEL_NAME)

    /**
     * Stages `pmrid_bayer.onnx` from APK assets into `filesDir/ml_onnx_models`
     * so both Kotlin and native RAW capture paths can invoke it with zero download delay.
     */
    suspend fun warmStage(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val file = OnnxEnhancementRunner.modelFile(context, MODEL_NAME)
            val ok = file.isFile && file.length() > 1024L
            if (ok) PLog.i(TAG, "Bayer RAW denoiser staged: ${file.name} (${file.length() / 1024} KB)")
            ok
        }.getOrDefault(false)
    }

    /**
     * Runs RAM-guarded tiled neural denoising using `pmrid_bayer.onnx` when available.
     * Falls back safely to returning `source` untouched if memory is tight or inference fails.
     */
    suspend fun denoiseIfAvailable(
        context: Context,
        source: Bitmap,
        iso: Int,
        tileSize: Int = 256,
    ): Bitmap = withContext(Dispatchers.Default) {
        val res = DeviceCapabilityProfile.current()?.resources
        if (res != null && (res.lowMemory || res.backoffScale <= 0.25f)) {
            PLog.d(TAG, "Skipping Bayer RAW denoise under low-memory pressure")
            return@withContext source
        }
        if (!isAvailable(context)) return@withContext source
        val isoSigma = (iso / 6400f).coerceIn(0.02f, 0.20f)
        OnnxEnhancementRunner.runTiledRgb(
            context = context,
            modelName = MODEL_NAME,
            source = source,
            tileSize = tileSize,
            scale = 1,
            sigma = isoSigma,
        ) ?: source
    }
}
