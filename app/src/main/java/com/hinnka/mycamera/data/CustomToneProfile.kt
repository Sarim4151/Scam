package com.hinnka.mycamera.data

import org.json.JSONObject
import java.io.File

/**
 * Shareable JSON tone profile capturing a complete rendering look (engine, film stock,
 * grain, halation, vignette, white balance, and contrast) for easy import/export.
 */
data class CustomToneProfile(
    val name: String,
    val author: String = "",
    val renderingEngine: String = "Standard",
    val filmStockId: String? = null,
    val grainAmount: Float = 0f,
    val halationAmount: Float = 0f,
    val vignetteAmount: Float = 0f,
    val wbTemperatureShift: Float = 0f,
    val wbTintShift: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val notes: String = "",
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schema", "scam_tone_profile_v1")
        put("name", name)
        put("author", author)
        put("renderingEngine", renderingEngine)
        if (!filmStockId.isNullOrBlank()) put("filmStockId", filmStockId)
        put("grainAmount", grainAmount.toDouble())
        put("halationAmount", halationAmount.toDouble())
        put("vignetteAmount", vignetteAmount.toDouble())
        put("wbTemperatureShift", wbTemperatureShift.toDouble())
        put("wbTintShift", wbTintShift.toDouble())
        put("contrast", contrast.toDouble())
        put("saturation", saturation.toDouble())
        put("notes", notes)
    }.toString(2)

    fun exportToFile(file: File): Boolean = runCatching {
        file.parentFile?.mkdirs()
        file.writeText(toJsonString(), Charsets.UTF_8)
        true
    }.getOrDefault(false)

    companion object {
        fun fromJsonString(json: String?): CustomToneProfile? {
            if (json.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(json)
                CustomToneProfile(
                    name = obj.optString("name", "Imported Look").ifBlank { "Imported Look" },
                    author = obj.optString("author", ""),
                    renderingEngine = obj.optString("renderingEngine", "Standard"),
                    filmStockId = obj.optString("filmStockId").takeIf { it.isNotBlank() },
                    grainAmount = obj.optDouble("grainAmount", 0.0).toFloat().coerceIn(0f, 1f),
                    halationAmount = obj.optDouble("halationAmount", 0.0).toFloat().coerceIn(0f, 1f),
                    vignetteAmount = obj.optDouble("vignetteAmount", 0.0).toFloat().coerceIn(0f, 1f),
                    wbTemperatureShift = obj.optDouble("wbTemperatureShift", 0.0).toFloat().coerceIn(-1f, 1f),
                    wbTintShift = obj.optDouble("wbTintShift", 0.0).toFloat().coerceIn(-1f, 1f),
                    contrast = obj.optDouble("contrast", 0.0).toFloat().coerceIn(-1f, 1f),
                    saturation = obj.optDouble("saturation", 0.0).toFloat().coerceIn(-1f, 1f),
                    notes = obj.optString("notes", ""),
                )
            }.getOrNull()
        }

        fun importFromFile(file: File): CustomToneProfile? {
            if (!file.isFile) return null
            return fromJsonString(runCatching { file.readText(Charsets.UTF_8) }.getOrNull())
        }
    }
}
