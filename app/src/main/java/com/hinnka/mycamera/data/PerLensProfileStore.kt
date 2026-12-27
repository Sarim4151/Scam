package com.hinnka.mycamera.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Remembers favorite film stock, EV bias, and sharpening independently per lens ID
 * (Front, Main, Macro, Ultra-Wide).
 */
data class LensFavoriteProfile(
    val filmStockId: String? = null,
    val evBiasSteps: Int = 0,
    val sharpening: Float = 0.5f,
    val renderingEngine: String? = null,
)

object PerLensProfileStore {
    private fun fileFor(context: Context): File = File(context.filesDir, "per_lens_profiles.json")

    private fun readRoot(context: Context): JSONObject {
        val f = fileFor(context)
        if (!f.isFile) return JSONObject()
        return runCatching { JSONObject(f.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
    }

    fun get(context: Context, lensId: String): LensFavoriteProfile {
        val obj = readRoot(context).optJSONObject(lensId) ?: return LensFavoriteProfile()
        return LensFavoriteProfile(
            filmStockId = obj.optString("filmStockId").takeIf { it.isNotBlank() },
            evBiasSteps = obj.optInt("evBiasSteps", 0),
            sharpening = obj.optDouble("sharpening", 0.5).toFloat().coerceIn(0f, 1f),
            renderingEngine = obj.optString("renderingEngine").takeIf { it.isNotBlank() },
        )
    }

    fun save(context: Context, lensId: String, profile: LensFavoriteProfile) {
        runCatching {
            val root = readRoot(context)
            root.put(
                lensId,
                JSONObject().apply {
                    if (!profile.filmStockId.isNullOrBlank()) put("filmStockId", profile.filmStockId)
                    put("evBiasSteps", profile.evBiasSteps)
                    put("sharpening", profile.sharpening.toDouble())
                    if (!profile.renderingEngine.isNullOrBlank()) put("renderingEngine", profile.renderingEngine)
                },
            )
            fileFor(context).writeText(root.toString(2), Charsets.UTF_8)
        }
    }
}
