package com.hinnka.mycamera.ml

import android.os.Build
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.hinnka.mycamera.utils.PLog
import org.tensorflow.lite.Interpreter
import java.io.File

/**
 * Hardware accelerator selector for LiteRT / TensorFlow Lite models:
 * - Tries LiteRT GPU (`CompiledModel` with `Accelerator.GPU` FP16) for Float models
 *   (fast on MediaTek Mali GPUs & Snapdragon Adreno GPUs)
 * - Probes Android NNAPI / NPU / MediaTek NeuroPilot APU (API 28..34)
 * - Falls back cleanly to multi-threaded XNNPACK ARM64 CPU execution.
 */
object NpuDelegateHelper {
    private const val TAG = "NpuDelegateHelper"

    enum class Backend(val label: String) {
        LITERT_GPU("LiteRT GPU (Mali/Adreno)"),
        NNAPI_NPU("NNAPI / NPU"),
        XNNPACK_CPU("XNNPACK CPU"),
    }

    data class OptionsResult(
        val options: Interpreter.Options,
        val backend: Backend,
    )

    fun tryCreateLiteRtGpuModel(file: File): CompiledModel? {
        return runCatching {
            val opts = CompiledModel.Options(Accelerator.GPU).apply {
                gpuOptions = CompiledModel.GpuOptions(
                    precision = CompiledModel.GpuOptions.Precision.FP16,
                )
            }
            CompiledModel.create(file.absolutePath, opts, null)
        }.onFailure {
            PLog.w(TAG, "LiteRT GPU unavailable for ${file.name}, using NNAPI/XNNPACK: ${it.message}")
        }.getOrNull()
    }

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
