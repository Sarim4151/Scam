package com.hinnka.mycamera.camera

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Dedicated opt-in gate for device/sensor-specific optimizations.
 * Defaults to OFF so Scam behaves identically and universally across every Android phone.
 */
object SensorSpecificTuningState {
    private const val PREFS_NAME = "scam_universal_tuning_prefs"
    private const val KEY_ENABLED = "sensor_specific_tuning_enabled"

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _enabled.value = prefs.getBoolean(KEY_ENABLED, false)
            loaded = true
        }
    }

    fun setEnabled(context: Context, value: Boolean) {
        _enabled.value = value
        loaded = true
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, value)
                .apply()
        }
    }

    fun toggle(context: Context): Boolean {
        val next = !_enabled.value
        setEnabled(context, next)
        return next
    }
}
