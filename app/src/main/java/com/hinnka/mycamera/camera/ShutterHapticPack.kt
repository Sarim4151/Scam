package com.hinnka.mycamera.camera

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tactile shutter feedback profiles using Android VibrationEffect waveforms.
 */
enum class ShutterHapticProfile(val label: String) {
    MECHANICAL_LEAF("Mechanical Leaf"),
    RANGEFINDER_CLICK("Rangefinder Click"),
    MEDIUM_FORMAT_SLAP("Medium Format Slap"),
    SILENT_STEALTH("Silent Stealth"),
}

object ShutterHapticPack {
    private const val PREFS_NAME = "scam_shutter_haptics"
    private const val KEY_PROFILE = "profile"

    private val _profile = MutableStateFlow(ShutterHapticProfile.RANGEFINDER_CLICK)
    val profile: StateFlow<ShutterHapticProfile> = _profile.asStateFlow()

    fun ensureLoaded(context: Context) {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PROFILE, null)
        _profile.value = ShutterHapticProfile.entries.firstOrNull { it.name == raw }
            ?: ShutterHapticProfile.RANGEFINDER_CLICK
    }

    fun setProfile(context: Context, next: ShutterHapticProfile) {
        _profile.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILE, next.name)
            .apply()
    }

    fun performShutterHaptic(context: Context) {
        val active = _profile.value
        if (active == ShutterHapticProfile.SILENT_STEALTH) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!vibrator.hasVibrator()) return
        val effect = when (active) {
            ShutterHapticProfile.MECHANICAL_LEAF ->
                VibrationEffect.createWaveform(longArrayOf(0, 14, 18, 8), intArrayOf(0, 180, 0, 90), -1)
            ShutterHapticProfile.RANGEFINDER_CLICK ->
                VibrationEffect.createOneShot(10, 150)
            ShutterHapticProfile.MEDIUM_FORMAT_SLAP ->
                VibrationEffect.createWaveform(longArrayOf(0, 26, 22, 18), intArrayOf(0, 255, 0, 160), -1)
            ShutterHapticProfile.SILENT_STEALTH -> return
        }
        runCatching { vibrator.vibrate(effect) }
    }
}
