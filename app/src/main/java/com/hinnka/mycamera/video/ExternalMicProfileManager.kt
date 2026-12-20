package com.hinnka.mycamera.video

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

/**
 * Auto-detects external USB-C / BLE / wired microphones and persists per-mic
 * input gain and safety-limiter presets for Cinema mode.
 */
object ExternalMicProfileManager {
    private const val PREFS_NAME = "scam_external_mic_profiles"

    data class MicDeviceSummary(
        val id: String,
        val label: String,
        val isExternal: Boolean,
        val savedGainDb: Float = 0f,
        val savedLimiter: Boolean = true,
    )

    fun detectActiveMic(context: Context): MicDeviceSummary {
        val audioManager = runCatching {
            context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull() ?: return MicDeviceSummary("builtin", "Internal Mic", false)

        val inputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        }.getOrNull().orEmpty()

        val external = inputs.firstOrNull { dev ->
            dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        val selected = external ?: inputs.firstOrNull()
        val label = selected?.productName?.toString()?.takeIf { it.isNotBlank() }
            ?: if (external != null) "USB-C / Ext Mic" else "Internal Mic"
        val key = "${selected?.type ?: 0}_$label"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null)
        var gain = 0f
        var limiter = true
        if (raw != null) {
            runCatching {
                val j = JSONObject(raw)
                gain = j.optDouble("gain", 0.0).toFloat()
                limiter = j.optBoolean("limiter", true)
            }
        }
        return MicDeviceSummary(
            id = key,
            label = label,
            isExternal = external != null,
            savedGainDb = gain,
            savedLimiter = limiter,
        )
    }

    fun saveProfile(context: Context, micId: String, gainDb: Float, limiter: Boolean) {
        val j = JSONObject().apply {
            put("gain", gainDb.toDouble())
            put("limiter", limiter)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(micId, j.toString())
            .apply()
    }

    fun registerHotPlugCallback(
        context: Context,
        onMicChanged: (MicDeviceSummary) -> Unit,
    ): AudioDeviceCallback? {
        val audioManager = runCatching {
            context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull() ?: return null
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                onMicChanged(detectActiveMic(context))
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                onMicChanged(detectActiveMic(context))
            }
        }
        runCatching {
            audioManager.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        }
        return cb
    }

    fun unregisterHotPlugCallback(context: Context, callback: AudioDeviceCallback?) {
        if (callback == null) return
        val audioManager = runCatching {
            context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull() ?: return
        runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
    }
}
