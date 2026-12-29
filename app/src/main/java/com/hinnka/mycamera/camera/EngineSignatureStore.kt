package com.hinnka.mycamera.camera

import android.content.Context
import com.hinnka.mycamera.raw.RawRenderingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EngineSignatureLook(
    val contrast: Float = 1.0f,
    val warmth: Float = 0.0f,
    val grain: Float = 0.0f,
    val sharpness: Float = 1.0f,
    val saved: Boolean = false,
)

/**
 * Per-Engine Custom "Signature Look" Store: remembers preferred contrast, warmth,
 * grain, and sharpness independently for every one of the 33 [RawRenderingEngine]s.
 */
object EngineSignatureStore {
    private const val PREFS_NAME = "scam_engine_signatures"
    private val _looks = MutableStateFlow<Map<String, EngineSignatureLook>>(emptyMap())
    val looks: StateFlow<Map<String, EngineSignatureLook>> = _looks.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val map = mutableMapOf<String, EngineSignatureLook>()
            for (engine in RawRenderingEngine.entries) {
                val key = engine.name
                if (prefs.getBoolean("${key}_saved", false)) {
                    map[key] = EngineSignatureLook(
                        contrast = prefs.getFloat("${key}_contrast", 1.0f).coerceIn(0.6f, 1.5f),
                        warmth = prefs.getFloat("${key}_warmth", 0.0f).coerceIn(-1.0f, 1.0f),
                        grain = prefs.getFloat("${key}_grain", 0.0f).coerceIn(0.0f, 0.5f),
                        sharpness = prefs.getFloat("${key}_sharpness", 1.0f).coerceIn(0.0f, 2.0f),
                        saved = true,
                    )
                }
            }
            _looks.value = map
            loaded = true
        }
    }

    fun get(context: Context, engine: RawRenderingEngine): EngineSignatureLook {
        ensureLoaded(context)
        return _looks.value[engine.name] ?: EngineSignatureLook()
    }

    fun save(context: Context, engine: RawRenderingEngine, look: EngineSignatureLook) {
        ensureLoaded(context)
        val saved = look.copy(saved = true)
        _looks.update { it + (engine.name to saved) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat("${engine.name}_contrast", saved.contrast)
            .putFloat("${engine.name}_warmth", saved.warmth)
            .putFloat("${engine.name}_grain", saved.grain)
            .putFloat("${engine.name}_sharpness", saved.sharpness)
            .putBoolean("${engine.name}_saved", true)
            .apply()
    }

    fun clear(context: Context, engine: RawRenderingEngine) {
        ensureLoaded(context)
        _looks.update { it - engine.name }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("${engine.name}_contrast")
            .remove("${engine.name}_warmth")
            .remove("${engine.name}_grain")
            .remove("${engine.name}_sharpness")
            .remove("${engine.name}_saved")
            .apply()
    }
}
