package com.hinnka.mycamera.camera

import android.content.Context

enum class CameraLensSlot(val key: String, val label: String) {
    ULTRAWIDE("uw", "Ultrawide"),
    MAIN("main", "Main"),
    TELE("tele", "Tele"),
}

data class PerLensTuning(
    val sharpening: Float = 0.5f,
    val warmth: Float = 0.0f,
    val noiseReduction: Float = 0.5f,
)

/**
 * Persists preferred sharpening, warmth, and noise reduction separately per physical lens slot
 * (Ultrawide / Main / Tele) so switching lenses automatically recalls each lens's sweet spot.
 */
object PerLensTuningStore {
    private const val PREFS_NAME = "scam_per_lens_tuning"

    fun load(context: Context, slot: CameraLensSlot): PerLensTuning {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = slot.key
        return PerLensTuning(
            sharpening = sp.getFloat("${p}_sharp", 0.5f),
            warmth = sp.getFloat("${p}_warmth", 0.0f),
            noiseReduction = sp.getFloat("${p}_nr", 0.5f),
        )
    }

    fun save(context: Context, slot: CameraLensSlot, tuning: PerLensTuning) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = slot.key
        sp.edit()
            .putFloat("${p}_sharp", tuning.sharpening.coerceIn(0f, 1f))
            .putFloat("${p}_warmth", tuning.warmth.coerceIn(-1f, 1f))
            .putFloat("${p}_nr", tuning.noiseReduction.coerceIn(0f, 1f))
            .apply()
    }

    fun classifySlot(focalLength35mm: Float): CameraLensSlot = when {
        focalLength35mm in 1f..19f -> CameraLensSlot.ULTRAWIDE
        focalLength35mm >= 45f -> CameraLensSlot.TELE
        else -> CameraLensSlot.MAIN
    }
}
