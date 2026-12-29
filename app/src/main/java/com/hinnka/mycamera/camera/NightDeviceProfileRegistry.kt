package com.hinnka.mycamera.camera

import android.os.Build

/**
 * Snap `device_filter.xml` / GCam libpatcher-inspired Night Mode profile registry.
 * Sensor-specific tuning remains **OFF by default**; users always get the clean [UNIVERSAL]
 * preset unless they explicitly opt in.
 */
object NightDeviceProfileRegistry {

    data class NightTuningProfile(
        val id: String,
        val label: String,
        val maxShadowLift: Float,
        val chromaDenoiseStrength: Float,
        val hotPixelThreshold: Float,
        val defaultHighlightGuard: Float,
        val note: String,
    )

    val UNIVERSAL = NightTuningProfile(
        id = "universal",
        label = "Universal Balanced",
        maxShadowLift = 0.65f,
        chromaDenoiseStrength = 0.72f,
        hotPixelThreshold = 34f,
        defaultHighlightGuard = 0.70f,
        note = "Safe calibrated defaults for all Android phones",
    )

    val DIMENSITY_IMX882 = NightTuningProfile(
        id = "dimensity_imx882",
        label = "IMX882 / Dimensity 7300",
        maxShadowLift = 0.74f,
        chromaDenoiseStrength = 0.80f,
        hotPixelThreshold = 28f,
        defaultHighlightGuard = 0.78f,
        note = "Stronger chroma floor cleanup for CMF Phone 1 / MT6878 high-ISO night shots",
    )

    val SNAPDRAGON_MAIN = NightTuningProfile(
        id = "snapdragon_main",
        label = "Snapdragon / LYT-IMX",
        maxShadowLift = 0.62f,
        chromaDenoiseStrength = 0.68f,
        hotPixelThreshold = 36f,
        defaultHighlightGuard = 0.72f,
        note = "Clean dynamic range balance for Snapdragon ISP sensors",
    )

    val ALL = listOf(UNIVERSAL, DIMENSITY_IMX882, SNAPDRAGON_MAIN)

    /** Returns the recommended profile when the user explicitly opts into sensor-specific tuning. */
    fun resolveProfile(sensorSpecificEnabled: Boolean): NightTuningProfile {
        if (!sensorSpecificEnabled) return UNIVERSAL
        val hw = "${Build.HARDWARE} ${Build.BOARD} ${Build.MODEL} ${Build.SOC_MODEL}".lowercase()
        return when {
            "mt6878" in hw || "a015" in hw || "cmf" in hw -> DIMENSITY_IMX882
            "qcom" in hw || "sm8" in hw || "sm7" in hw -> SNAPDRAGON_MAIN
            else -> UNIVERSAL
        }
    }
}
