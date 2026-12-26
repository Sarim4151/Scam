package com.hinnka.mycamera.camera

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class S25UltraConfig(
    val floatingShutterEnabled: Boolean = false,
    val floatingShutterX: Float = 0.84f,
    val floatingShutterY: Float = 0.62f,
    val highZoomStabilizerEnabled: Boolean = true,
    val zoomLockEngaged: Boolean = false,
    val quickShutterEnabled: Boolean = false,
    val docCornerHighlightEnabled: Boolean = false,
    val rememberLastMode: Boolean = true,
    val rememberLastZoom: Boolean = false,
    val rememberLastEv: Boolean = true,
)

/**
 * Lightweight, persisted store for S25 Ultra-inspired usability & fast-capture controls:
 * draggable floating shutter, high-zoom stabilizer/lock, quick-subject shutter, live document
 * corner guide, and granular session persistence toggles.
 */
object S25UltraStore {
    private const val PREFS_NAME = "scam_s25_ultra_prefs"
    private const val KEY_FLOATING = "floating_shutter"
    private const val KEY_FX = "floating_x"
    private const val KEY_FY = "floating_y"
    private const val KEY_ZOOM_STAB = "zoom_stab"
    private const val KEY_QUICK_SHUTTER = "quick_shutter"
    private const val KEY_DOC_GUIDE = "doc_guide"
    private const val KEY_REM_MODE = "rem_mode"
    private const val KEY_REM_ZOOM = "rem_zoom"
    private const val KEY_REM_EV = "rem_ev"

    private val _state = MutableStateFlow(S25UltraConfig())
    val state: StateFlow<S25UltraConfig> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _state.value = S25UltraConfig(
            floatingShutterEnabled = sp.getBoolean(KEY_FLOATING, false),
            floatingShutterX = sp.getFloat(KEY_FX, 0.84f).coerceIn(0.10f, 0.90f),
            floatingShutterY = sp.getFloat(KEY_FY, 0.62f).coerceIn(0.18f, 0.82f),
            highZoomStabilizerEnabled = sp.getBoolean(KEY_ZOOM_STAB, true),
            zoomLockEngaged = false,
            quickShutterEnabled = sp.getBoolean(KEY_QUICK_SHUTTER, false),
            docCornerHighlightEnabled = sp.getBoolean(KEY_DOC_GUIDE, false),
            rememberLastMode = sp.getBoolean(KEY_REM_MODE, true),
            rememberLastZoom = sp.getBoolean(KEY_REM_ZOOM, false),
            rememberLastEv = sp.getBoolean(KEY_REM_EV, true),
        )
        loaded = true
    }

    fun update(context: Context? = null, transform: (S25UltraConfig) -> S25UltraConfig) {
        val next = transform(_state.value)
        _state.value = next
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putBoolean(KEY_FLOATING, next.floatingShutterEnabled)
            putFloat(KEY_FX, next.floatingShutterX.coerceIn(0.10f, 0.90f))
            putFloat(KEY_FY, next.floatingShutterY.coerceIn(0.18f, 0.82f))
            putBoolean(KEY_ZOOM_STAB, next.highZoomStabilizerEnabled)
            putBoolean(KEY_QUICK_SHUTTER, next.quickShutterEnabled)
            putBoolean(KEY_DOC_GUIDE, next.docCornerHighlightEnabled)
            putBoolean(KEY_REM_MODE, next.rememberLastMode)
            putBoolean(KEY_REM_ZOOM, next.rememberLastZoom)
            putBoolean(KEY_REM_EV, next.rememberLastEv)
            apply()
        }
    }
}
