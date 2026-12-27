package com.hinnka.mycamera.camera

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Non-destructive Gallery recipe persistence for Virtual Reflector & Studio Background Lighting.
 * Lets users re-open any saved photo and re-adjust key light, background style/color, and
 * tracked subject region after capture.
 */
data class VirtualReflectorRecipe(
    val enabled: Boolean = false,
    val keyX: Float = 0.65f,
    val keyY: Float = 0.32f,
    val keyIntensity: Float = 1.0f,
    val keySoftness: Float = 0.55f,
    val keyR: Float = 1.0f,
    val keyG: Float = 0.96f,
    val keyB: Float = 0.90f,
    val bgStyleIndex: Int = 0, // 0=natural,1=gradient_dark,2=white,3=grey,4=color_gel
    val bgStrength: Float = 0.0f,
    val bgDim: Float = 0.0f,
    val bgR: Float = 1.0f,
    val bgG: Float = 1.0f,
    val bgB: Float = 1.0f,
    val regionCenterX: Float = 0.5f,
    val regionCenterY: Float = 0.45f,
    val regionHalfW: Float = 0.35f,
    val regionHalfH: Float = 0.40f,
) {
    fun toJsonString(): String {
        fun d(v: Float, fallback: Float, lo: Float, hi: Float): Double =
            (if (v.isFinite()) v else fallback).coerceIn(lo, hi).toDouble()
        return JSONObject().apply {
            put("enabled", enabled)
            put("keyX", d(keyX, 0.65f, 0f, 1f))
            put("keyY", d(keyY, 0.32f, 0f, 1f))
            put("keyIntensity", d(keyIntensity, 1.0f, 0f, 2f))
            put("keySoftness", d(keySoftness, 0.55f, 0.05f, 1f))
            put("keyR", d(keyR, 1.0f, 0f, 1f))
            put("keyG", d(keyG, 0.96f, 0f, 1f))
            put("keyB", d(keyB, 0.90f, 0f, 1f))
            put("bgStyleIndex", bgStyleIndex.coerceIn(0, 4))
            put("bgStrength", d(bgStrength, 0.0f, 0f, 1f))
            put("bgDim", d(bgDim, 0.0f, 0f, 0.85f))
            put("bgR", d(bgR, 1.0f, 0f, 1f))
            put("bgG", d(bgG, 1.0f, 0f, 1f))
            put("bgB", d(bgB, 1.0f, 0f, 1f))
            put("regionCenterX", d(regionCenterX, 0.5f, 0f, 1f))
            put("regionCenterY", d(regionCenterY, 0.45f, 0f, 1f))
            put("regionHalfW", d(regionHalfW, 0.35f, 0.05f, 1f))
            put("regionHalfH", d(regionHalfH, 0.40f, 0.05f, 1f))
        }.toString()
    }

    companion object {
        private fun safeFloat(obj: JSONObject, key: String, fallback: Float, lo: Float, hi: Float): Float =
            obj.optDouble(key, fallback.toDouble()).toFloat().takeIf { it.isFinite() }?.coerceIn(lo, hi) ?: fallback

        fun fromJsonString(json: String?): VirtualReflectorRecipe? {
            if (json.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(json)
                VirtualReflectorRecipe(
                    enabled = obj.optBoolean("enabled", false),
                    keyX = safeFloat(obj, "keyX", 0.65f, 0f, 1f),
                    keyY = safeFloat(obj, "keyY", 0.32f, 0f, 1f),
                    keyIntensity = safeFloat(obj, "keyIntensity", 1.0f, 0f, 2f),
                    keySoftness = safeFloat(obj, "keySoftness", 0.55f, 0.05f, 1f),
                    keyR = safeFloat(obj, "keyR", 1.0f, 0f, 1f),
                    keyG = safeFloat(obj, "keyG", 0.96f, 0f, 1f),
                    keyB = safeFloat(obj, "keyB", 0.90f, 0f, 1f),
                    bgStyleIndex = obj.optInt("bgStyleIndex", 0).coerceIn(0, 4),
                    bgStrength = safeFloat(obj, "bgStrength", 0.0f, 0f, 1f),
                    bgDim = safeFloat(obj, "bgDim", 0.0f, 0f, 0.85f),
                    bgR = safeFloat(obj, "bgR", 1.0f, 0f, 1f),
                    bgG = safeFloat(obj, "bgG", 1.0f, 0f, 1f),
                    bgB = safeFloat(obj, "bgB", 1.0f, 0f, 1f),
                    regionCenterX = safeFloat(obj, "regionCenterX", 0.5f, 0f, 1f),
                    regionCenterY = safeFloat(obj, "regionCenterY", 0.45f, 0f, 1f),
                    regionHalfW = safeFloat(obj, "regionHalfW", 0.35f, 0.05f, 1f),
                    regionHalfH = safeFloat(obj, "regionHalfH", 0.40f, 0.05f, 1f),
                )
            }.getOrNull()
        }
    }
}

object VirtualReflectorRecipeStore {
    private fun fileFor(context: Context, photoId: String): File {
        val dir = File(context.filesDir, "reflector_recipes").apply { mkdirs() }
        val safe = photoId.replace(Regex("[^A-Za-z0-9._-]"), "_").replace("..", "_")
        return File(dir, "$safe.json")
    }

    fun save(context: Context, photoId: String, recipe: VirtualReflectorRecipe) {
        runCatching {
            val target = fileFor(context, photoId)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(recipe.toJsonString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(recipe.toJsonString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun load(context: Context, photoId: String): VirtualReflectorRecipe? {
        val f = fileFor(context, photoId)
        if (!f.isFile) return null
        return VirtualReflectorRecipe.fromJsonString(runCatching { f.readText(Charsets.UTF_8) }.getOrNull())
    }

    fun delete(context: Context, photoId: String) {
        runCatching { fileFor(context, photoId).delete() }
    }
}
