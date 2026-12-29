package com.hinnka.mycamera.camera

import android.content.Context
import android.content.Intent
import com.hinnka.mycamera.raw.RawRenderingEngine
import com.hinnka.mycamera.utils.PublicExportHelper
import org.json.JSONObject

data class ScamLookPreset(
    val name: String,
    val engine: RawRenderingEngine,
    val wbKelvin: Int = 5500,
    val exposureEv: Float = 0f,
    val contrast: Float = 1f,
    val warmth: Float = 0f,
    val grain: Float = 0f,
    val halation: Float = 0f,
    val sharpness: Float = 1f,
) {
    fun toJsonString(): String = JSONObject().apply {
        put("format", "scam_preset_v1")
        put("name", name)
        put("engine", engine.name)
        put("wbKelvin", wbKelvin)
        put("exposureEv", exposureEv.toDouble())
        put("contrast", contrast.toDouble())
        put("warmth", warmth.toDouble())
        put("grain", grain.toDouble())
        put("halation", halation.toDouble())
        put("sharpness", sharpness.toDouble())
    }.toString(2)

    companion object {
        fun fromJsonString(json: String): ScamLookPreset? = runCatching {
            val obj = JSONObject(json)
            if (obj.optString("format") != "scam_preset_v1") return@runCatching null
            val engineName = obj.optString("engine")
            val engine = RawRenderingEngine.entries.firstOrNull { it.name == engineName }
                ?: RawRenderingEngine.Standard
            ScamLookPreset(
                name = obj.optString("name", "Imported Look"),
                engine = engine,
                wbKelvin = obj.optInt("wbKelvin", 5500).coerceIn(2000, 10000),
                exposureEv = obj.optDouble("exposureEv", 0.0).toFloat().coerceIn(-3f, 3f),
                contrast = obj.optDouble("contrast", 1.0).toFloat().coerceIn(0.6f, 1.5f),
                warmth = obj.optDouble("warmth", 0.0).toFloat().coerceIn(-1f, 1f),
                grain = obj.optDouble("grain", 0.0).toFloat().coerceIn(0f, 0.5f),
                halation = obj.optDouble("halation", 0.0).toFloat().coerceIn(0f, 0.5f),
                sharpness = obj.optDouble("sharpness", 1.0).toFloat().coerceIn(0f, 2f),
            )
        }.getOrNull()
    }
}

/**
 * Quick Preset Sharing: exports any look (rendering engine + WB + grain + halation + recipe)
 * as a lightweight `.scam` JSON file in `Downloads/Scam_Presets/` or via Android Share Sheet.
 */
object ScamPresetShareHelper {
    fun exportPresetFile(context: Context, preset: ScamLookPreset): String? {
        val safeName = preset.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "scam_look" }
        return PublicExportHelper.saveTextToDownloads(
            context = context,
            subDir = "Scam_Presets",
            fileName = "${safeName}_${System.currentTimeMillis()}.scam",
            content = preset.toJsonString(),
            mimeType = "application/json",
        )
    }

    fun sharePresetText(context: Context, preset: ScamLookPreset) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Scam Preset: ${preset.name}")
            putExtra(Intent.EXTRA_TEXT, preset.toJsonString())
        }
        val chooser = Intent.createChooser(intent, "Share Scam Preset")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
    }
}
