package com.hinnka.mycamera.camera

import android.os.Build
import com.hinnka.mycamera.utils.PLog
import java.util.Locale

/**
 * Detects the device's SoC / CPU / GPU family and selects the fastest safe acceleration
 * configuration for AI delegates, thread pinning, and OpenGL ES synchronization/precision.
 */
enum class SocFamily(val label: String) {
    MEDIATEK_DIMENSITY("MediaTek Dimensity/Helio"),
    QUALCOMM_SNAPDRAGON("Qualcomm Snapdragon"),
    SAMSUNG_EXYNOS("Samsung Exynos"),
    GOOGLE_TENSOR("Google Tensor"),
    UNISOC("Unisoc"),
    GENERIC("Generic ARM"),
}

data class ProcessorAccelConfig(
    val socFamily: SocFamily,
    val socName: String,
    val cpuCores: Int,
    val performanceThreads: Int,
    val useLiteRtXnnpack: Boolean,
    val useLiteRtGpuFp16: Boolean,
    val useOnnxXnnpack: Boolean,
    val useOnnxNnapiFp16: Boolean,
    val useMediumpColorMath: Boolean,
    val preferFenceSync: Boolean,
) {
    val summaryLabel: String
        get() = buildString {
            append("${socFamily.label} ($socName, ${cpuCores}c → ${performanceThreads}T)")
            val flags = mutableListOf<String>()
            if (useLiteRtGpuFp16) flags += "GPU-FP16"
            if (useLiteRtXnnpack || useOnnxXnnpack) flags += "XNNPACK"
            if (useOnnxNnapiFp16) flags += "NNAPI-FP16"
            if (preferFenceSync) flags += "FenceSync"
            if (flags.isNotEmpty()) append(" • ").append(flags.joinToString(" + "))
        }
}

object ProcessorAcceleratorProfile {
    private const val TAG = "ProcessorAccelProfile"

    @Volatile
    private var cached: ProcessorAccelConfig? = null

    @Volatile
    private var lastGlRenderer: String = ""

    fun updateGlRenderer(renderer: String?) {
        val clean = renderer?.trim().orEmpty()
        if (clean.isEmpty() || clean == lastGlRenderer) return
        lastGlRenderer = clean
        cached = detectInternal(clean)
        PLog.i(TAG, "Updated with GL_RENDERER='$clean': ${cached?.summaryLabel}")
    }

    fun current(): ProcessorAccelConfig {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: detectInternal(lastGlRenderer).also {
                cached = it
                PLog.i(TAG, "Detected processor profile: ${it.summaryLabel}")
            }
        }
    }

    private fun detectInternal(glRenderer: String): ProcessorAccelConfig {
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.orEmpty()
        } else ""
        val rawId = listOf(socModel, Build.HARDWARE, Build.BOARD, glRenderer)
            .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            .joinToString(" ")
        val lower = rawId.lowercase(Locale.US)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val family = when {
            lower.contains("tensor") || lower.contains("gs101") || lower.contains("gs201") ||
                lower.contains("zuma") || lower.contains("tokay") || lower.contains("caiman") -> SocFamily.GOOGLE_TENSOR
            lower.contains("dimensity") || lower.contains("helio") || lower.contains("mt6") ||
                lower.contains("mt8") || lower.contains("mediatek") -> SocFamily.MEDIATEK_DIMENSITY
            lower.contains("snapdragon") || lower.contains("qcom") || lower.contains("adreno") ||
                lower.contains("sm8") || lower.contains("sm7") || lower.contains("sm6") ||
                lower.contains("lahaina") || lower.contains("taro") || lower.contains("kalama") ||
                lower.contains("pineapple") -> SocFamily.QUALCOMM_SNAPDRAGON
            lower.contains("exynos") || lower.contains("s5e") || lower.contains("xclipse") -> SocFamily.SAMSUNG_EXYNOS
            lower.contains("unisoc") || lower.contains("ums") || lower.contains("spreadtrum") -> SocFamily.UNISOC
            else -> SocFamily.GENERIC
        }

        val isArm64 = Build.SUPPORTED_64_BIT_ABIS.any { it.contains("arm64") }
        val modernApi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        // Pin threads to performance core count on asymmetric big.LITTLE chips (avoids A55 spill jitter).
        val perfThreads = when (family) {
            SocFamily.MEDIATEK_DIMENSITY,
            SocFamily.QUALCOMM_SNAPDRAGON,
            SocFamily.SAMSUNG_EXYNOS,
            SocFamily.GOOGLE_TENSOR -> if (cores >= 6) 4 else (cores / 2).coerceIn(2, 4)
            SocFamily.UNISOC,
            SocFamily.GENERIC -> (cores / 2).coerceIn(2, 4)
        }

        // Mali/Immortalis, Adreno, and Xclipse GPUs all accelerate FP16 shader/delegate ops strongly.
        val hasStrongGpu = family == SocFamily.MEDIATEK_DIMENSITY ||
            family == SocFamily.QUALCOMM_SNAPDRAGON ||
            family == SocFamily.SAMSUNG_EXYNOS ||
            family == SocFamily.GOOGLE_TENSOR ||
            lower.contains("mali") || lower.contains("immortalis") || lower.contains("adreno") || lower.contains("xclipse")

        val useNnapiFp16 = modernApi && isArm64 && (
            family == SocFamily.QUALCOMM_SNAPDRAGON ||
                family == SocFamily.MEDIATEK_DIMENSITY ||
                family == SocFamily.GOOGLE_TENSOR
            )

        val displaySoc = socModel.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            ?: Build.HARDWARE.takeIf { it.isNotBlank() }
            ?: "Unknown"

        return ProcessorAccelConfig(
            socFamily = family,
            socName = displaySoc,
            cpuCores = cores,
            performanceThreads = perfThreads,
            useLiteRtXnnpack = isArm64,
            useLiteRtGpuFp16 = hasStrongGpu && modernApi,
            useOnnxXnnpack = isArm64,
            useOnnxNnapiFp16 = useNnapiFp16,
            useMediumpColorMath = hasStrongGpu,
            preferFenceSync = modernApi,
        )
    }
}
