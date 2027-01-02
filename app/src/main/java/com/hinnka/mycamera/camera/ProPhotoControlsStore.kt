package com.hinnka.mycamera.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

data class CustomModeSlotData(
    val slot: String, // "C1", "C2", "C3"
    val engineName: String = "",
    val iso: Int = 0,
    val shutterNs: Long = 0L,
    val wbKelvin: Int = 0,
    val zoomRatio: Float = 0f,
    val evComp: Int = 0,
    val videoLogName: String = "",
    val depthOn: Boolean = false,
    val saved: Boolean = false,
)

data class ProPhotoControlsState(
    val zslBestFrameEnabled: Boolean = true,
    val autoLevelEnabled: Boolean = false,
    val smartBestFrameEnabled: Boolean = false,
    val autoMacroHintEnabled: Boolean = true,
    val rgbClipMonitorEnabled: Boolean = false,
    val autoIsoMinShutterDenom: Int = 0, // 0=Auto, 60, 125, 250, 500
    val asyncSaveThrottleEnabled: Boolean = true,
    val autoHighIsoDenoise: Boolean = false,
    val vividColorBoost: Boolean = false,
    val allowCustomEngineInPhoto: Boolean = false,
    val activeSlot: String = "",
    val customSlots: Map<String, CustomModeSlotData> = emptyMap(),
)

/**
 * Normal & Pro Photo controls store:
 * - C1 / C2 / C3 custom mode slots (persisted)
 * - Auto-ISO minimum shutter floor rule
 * - Smart Auto-Level horizon straighten helper
 * - Top-Shot / Best-Frame sharpness scorer
 * - Auto Macro distance hint
 * - Memory-aware async save queue throttle
 */
object ProPhotoControlsStore {
    private const val PREFS_NAME = "scam_pro_photo_controls"
    private val _state = MutableStateFlow(ProPhotoControlsState())
    val state: StateFlow<ProPhotoControlsState> = _state.asStateFlow()

    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    fun setSheetOpen(open: Boolean) {
        _sheetOpen.value = open
    }

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val slots = listOf("C1", "C2", "C3").associateWith { slot ->
                CustomModeSlotData(
                    slot = slot,
                    engineName = sp.getString("${slot}_engine", "") ?: "",
                    iso = sp.getInt("${slot}_iso", 0),
                    shutterNs = sp.getLong("${slot}_shutter", 0L),
                    wbKelvin = sp.getInt("${slot}_wb", 0),
                    zoomRatio = sp.getFloat("${slot}_zoom", 0f),
                    evComp = sp.getInt("${slot}_ev", 0),
                    videoLogName = sp.getString("${slot}_vlog", "") ?: "",
                    depthOn = sp.getBoolean("${slot}_depth", false),
                    saved = sp.getBoolean("${slot}_saved", false),
                )
            }
            _state.value = ProPhotoControlsState(
                zslBestFrameEnabled = sp.getBoolean("zsl_best", true),
                autoLevelEnabled = sp.getBoolean("auto_level", false),
                smartBestFrameEnabled = sp.getBoolean("smart_best", false),
                autoMacroHintEnabled = sp.getBoolean("macro_hint", true),
                rgbClipMonitorEnabled = sp.getBoolean("rgb_clip", false),
                autoIsoMinShutterDenom = sp.getInt("min_shutter_denom", 0),
                asyncSaveThrottleEnabled = sp.getBoolean("save_throttle", true),
                autoHighIsoDenoise = sp.getBoolean("auto_high_iso_denoise", false),
                vividColorBoost = sp.getBoolean("vivid_color_boost", false),
                allowCustomEngineInPhoto = sp.getBoolean("allow_engine_in_photo", false),
                activeSlot = sp.getString("active_slot", "") ?: "",
                customSlots = slots,
            )
            loaded = true
        }
    }

    fun update(context: Context, transform: (ProPhotoControlsState) -> ProPhotoControlsState) {
        ensureLoaded(context)
        val next = transform(_state.value)
        _state.value = next
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean("zsl_best", next.zslBestFrameEnabled)
                .putBoolean("auto_level", next.autoLevelEnabled)
                .putBoolean("smart_best", next.smartBestFrameEnabled)
                .putBoolean("macro_hint", next.autoMacroHintEnabled)
                .putBoolean("rgb_clip", next.rgbClipMonitorEnabled)
                .putInt("min_shutter_denom", next.autoIsoMinShutterDenom)
                .putBoolean("save_throttle", next.asyncSaveThrottleEnabled)
                .putBoolean("auto_high_iso_denoise", next.autoHighIsoDenoise)
                .putBoolean("vivid_color_boost", next.vividColorBoost)
                .putBoolean("allow_engine_in_photo", next.allowCustomEngineInPhoto)
                .putString("active_slot", next.activeSlot)
                .apply()
        }
    }

    fun saveSlot(context: Context, data: CustomModeSlotData) {
        ensureLoaded(context)
        val saved = data.copy(saved = true)
        _state.update {
            it.copy(
                activeSlot = saved.slot,
                customSlots = it.customSlots + (saved.slot to saved),
            )
        }
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString("${saved.slot}_engine", saved.engineName)
                .putInt("${saved.slot}_iso", saved.iso)
                .putLong("${saved.slot}_shutter", saved.shutterNs)
                .putInt("${saved.slot}_wb", saved.wbKelvin)
                .putFloat("${saved.slot}_zoom", saved.zoomRatio)
                .putInt("${saved.slot}_ev", saved.evComp)
                .putString("${saved.slot}_vlog", saved.videoLogName)
                .putBoolean("${saved.slot}_depth", saved.depthOn)
                .putBoolean("${saved.slot}_saved", true)
                .apply()
        }
    }

    /** Scales concurrent post-process save slots cleanly with free RAM. */
    fun recommendedMaxConcurrentSaves(): Int {
        if (!_state.value.asyncSaveThrottleEnabled) return 4
        val res = DeviceCapabilityProfile.current()?.resources ?: return 2
        return when {
            res.lowMemory || res.backoffScale <= 0.25f -> 1
            res.backoffScale < 1.0f -> 2
            else -> 3
        }
    }

    /** Zero-crop fast path when |rollDeg| < 0.5°; gently rotates crooked horizons otherwise. */
    fun autoLevelBitmap(source: Bitmap, rollDegrees: Float): Bitmap {
        if (!_state.value.autoLevelEnabled || source.isRecycled || abs(rollDegrees) < 0.5f || abs(rollDegrees) > 12f) {
            return source
        }
        return runCatching {
            val mat = Matrix().apply { postRotate(-rollDegrees, source.width / 2f, source.height / 2f) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, mat, true)
        }.getOrDefault(source)
    }

    /**
     * Multi-tile FocusTiles sharpness scorer (inspired by Dinesh 1.29.8).
     * Evaluates a 3x3 grid using true luma Laplacian variance, weighting center 2.0x,
     * mid-edges 1.2x, and corners 0.7x for reliable Top-Shot / Best-Frame selection.
     */
    fun scoreSharpness(bitmap: Bitmap): Float {
        if (bitmap.isRecycled || bitmap.width < 24 || bitmap.height < 24) return 0f
        fun luma(px: Int): Float =
            0.2126f * ((px shr 16) and 0xFF) + 0.7152f * ((px shr 8) and 0xFF) + 0.0722f * (px and 0xFF)
        val tw = bitmap.width / 3
        val th = bitmap.height / 3
        var weightedSum = 0f
        var weightTotal = 0f
        for (ty in 0..2) {
            for (tx in 0..2) {
                val weight = when {
                    tx == 1 && ty == 1 -> 2.0f
                    tx == 1 || ty == 1 -> 1.2f
                    else -> 0.7f
                }
                val startX = tx * tw
                val startY = ty * th
                val stepX = (tw / 8).coerceAtLeast(1)
                val stepY = (th / 8).coerceAtLeast(1)
                var acc = 0f
                var count = 0
                var y = startY + stepY
                while (y < startY + th - stepY) {
                    var x = startX + stepX
                    while (x < startX + tw - stepX) {
                        val c = luma(bitmap.getPixel(x, y))
                        val l = luma(bitmap.getPixel(x - stepX, y))
                        val r = luma(bitmap.getPixel(x + stepX, y))
                        val u = luma(bitmap.getPixel(x, y - stepY))
                        val d = luma(bitmap.getPixel(x, y + stepY))
                        acc += abs(4f * c - l - r - u - d)
                        count += 1
                        x += stepX
                    }
                    y += stepY
                }
                if (count > 0) {
                    weightedSum += (acc / count) * weight
                    weightTotal += weight
                }
            }
        }
        return if (weightTotal > 0f) weightedSum / weightTotal else 0f
    }
}
