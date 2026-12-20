package com.hinnka.mycamera.ml

import android.os.Build
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.Interpreter

/**
 * Hardware accelerator selector for LiteRT / TensorFlow Lite models:
 * probes Android NNAPI / NPU (when supported and stable) and falls back cleanly
 * to multi-threaded XNNPACK CPU execution without crashing on OEM drivers.
 */
object NpuDelegateHelper {
    private const val TAG = "NpuDelegateHelper"

    enum class Backend(val label: String) {
        NNAPI_NPU("NNAPI / NPU"),
        XNNPACK_CPU("XNNPACK CPU"),
    }

    data class OptionsResult(
        val options: Interpreter.Options,
        val backend: Backend,
    )

    fun buildOptimizedOptions(
        preferNpu: Boolean = true,
        cpuThreads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 6),
    ): OptionsResult {
        if (preferNpu && Build.VERSION.SDK_INT in Build.VERSION_CODES.P..Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nnapiOpts = runCatching {
                Interpreter.Options().apply {
                    setNumThreads(cpuThreads)
                    setUseNNAPI(true)
                }
            }.onFailure {
                PLog.w(TAG, "NNAPI delegate unavailable, falling back to XNNPACK: ${it.message}")
            }.getOrNull()
            if (nnapiOpts != null) {
                return OptionsResult(nnapiOpts, Backend.NNAPI_NPU)
            }
        }
        val cpuOpts = Interpreter.Options().apply {
            setNumThreads(cpuThreads)
            setUseXNNPACK(true)
        }
        return OptionsResult(cpuOpts, Backend.XNNPACK_CPU)
    }
}
