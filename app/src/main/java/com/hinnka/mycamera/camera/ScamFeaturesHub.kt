package com.hinnka.mycamera.camera

import android.content.Context
import com.hinnka.mycamera.preview.FocusPeakingStyle
import com.hinnka.mycamera.preview.GhostGuideOverlayState
import com.hinnka.mycamera.preview.ProAssistState
import com.hinnka.mycamera.preview.WaveformMonitorRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Central persistent toggle registry for every added feature so each one can be
 * switched ON or OFF independently from the dedicated viewfinder Features Hub tab.
 */
enum class FeatureCategory(val label: String) {
    ALL("All"),
    CAPTURE("Capture"),
    COLOR("Color & Film"),
    MONITORS("Monitors"),
    GALLERY("Gallery & AI"),
}

data class FeatureToggleSpec(
    val id: String,
    val title: String,
    val description: String,
    val category: FeatureCategory,
    val defaultEnabled: Boolean = false,
)

object ScamFeaturesHub {
    private const val PREFS_NAME = "scam_features_hub_prefs"

    const val ID_FAST_PHOTO_3FRAME = "fast_photo_3frame"
    const val ID_AE_BRACKET = "ae_bracket_plan"
    const val ID_MULTIPLE_EXPOSURE = "multiple_exposure"
    const val ID_VOICE_SHUTTER = "voice_shutter"
    const val ID_MTB_ALIGNER = "mtb_exposure_aligner"
    const val ID_ABERRATION_FIX = "lens_aberration_fix"
    const val ID_SENSOR_TUNING = "sensor_specific_tuning"
    const val ID_PER_LENS_PROFILE = "per_lens_profile_memory"

    const val ID_AUTO_TONE_LUT = "auto_tone_adaptive_lut"
    const val ID_LUMINANCE_GRAIN = "luminance_weighted_grain"
    const val ID_MULTI_ZONE_WB = "multi_zone_wb"
    const val ID_SEMANTIC_LAYERS = "semantic_layer_finishing"
    const val ID_WAVELET_SHARPEN = "wavelet_sharpen_impulse"
    const val ID_RETRO_PRESETS = "retro_film_presets"
    const val ID_STUDIO_PRESETS = "studio_lighting_presets"
    const val ID_CUSTOM_TONE_JSON = "custom_tone_profile_json"

    const val ID_FOCUS_PEAKING = "focus_peaking"
    const val ID_IRE_ZEBRA = "ire_zebra_clipping"
    const val ID_IRE_FALSE_COLOR = "ire_false_color"
    const val ID_WAVEFORM = "waveform_monitor"
    const val ID_FOCUS_RACK_PULL = "focus_rack_pull_abc"
    const val ID_GYROFLOW_CSV = "gyroflow_gcsv_export"

    const val ID_EDIT_VERSIONS = "gallery_edit_versions"
    const val ID_LOCAL_MASKS = "gallery_local_masks"
    const val ID_EXIF_CLIPPING = "exif_clipping_stats"
    const val ID_ONNX_NIGHT_SR = "onnx_night_and_sr"
    const val ID_CRASH_DIAGNOSTICS = "crash_diagnostics_capture"

    // Novel computational & creative modes
    const val ID_SNIPER_SHUTTER = "sniper_stillness_shutter"
    const val ID_MICRO_TREMOR_SR = "micro_tremor_pixel_shift"
    const val ID_ROLLING_SHUTTER_DESKEW = "rolling_shutter_deskew"
    const val ID_ACOUSTIC_TRANSIENT = "acoustic_transient_trigger"
    const val ID_FLICKER_PHASE_LOCK = "flicker_phase_lock"
    const val ID_SOFTWARE_CPL = "software_cpl_filter"
    const val ID_DUAL_LIGHT_WB = "dual_light_wb_mixer"
    const val ID_VIRTUAL_ND_BRUSH = "virtual_nd_motion_brush"
    const val ID_GHOST_GUIDE = "ghost_guide_overlay"
    const val ID_FILM_CLONER = "film_stock_lut_cloner"
    const val ID_ZONE_TRAP_FOCUS = "zone_trap_focus_shutter"
    const val ID_DARKROOM_ROLL = "darkroom_roll_mode"
    const val ID_CONCERT_MODE = "concert_mode"

    // Open-source color & non-destructive editing upgrades
    const val ID_RAW_ALCHEMY_LOG_LUT = "raw_alchemy_log_lut_bridge"
    const val ID_XMP_PRESET_IMPORT = "emulsion_xmp_preset_importer"
    const val ID_CHROMACAL_CCM = "chromacal_ccm_calibrator"
    const val ID_CAMERA_COLOR_MATCH = "camera_color_matcher"
    const val ID_RAPIDRAW_EDIT_STACK = "rapidraw_edit_stack"
    const val ID_CUSTOM_ENGINE_STUDIO = "custom_engine_calibration_studio"

    // Pro Video Log LUT Preview & HUD upgrades
    const val ID_PRO_VIDEO_LOG_HUD = "pro_video_log_hud"
    const val ID_STEREO_AUDIO_HUD = "stereo_audio_meter_hud"
    const val ID_VIDEO_REMAINING_TIME = "video_remaining_time_hud"
    const val ID_VIDEO_TUNING = "video_image_tuning"

    // Universal Night Mode
    const val ID_NIGHT_MODE = "universal_night_mode"
    const val ID_NIGHT_ADVANCED_STACK = "night_advanced_stack"

    val ALL_FEATURES = listOf(
        // Capture & Optics
        FeatureToggleSpec(ID_FAST_PHOTO_3FRAME, "Fast 3-Frame Photo Mode", "Lightweight 3-frame ZSL photo bursts in normal Photo mode", FeatureCategory.CAPTURE, defaultEnabled = true),
        FeatureToggleSpec(ID_AE_BRACKET, "Auto Exposure Bracketing (-2/0/+2 EV)", "Hardware-clamped HDR/panorama bracket triplets", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_MULTIPLE_EXPOSURE, "Multiple Exposure (2–9 Frames)", "Blend sequential frames live with Screen/Add/Lighten", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_VOICE_SHUTTER, "Voice-Activated Shutter", "Offline RMS energy-burst hands-free shutter trigger", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_MTB_ALIGNER, "MTB Frame Aligner (Hugin-Style)", "Ghost-free alignment across handheld HDR bracket exposures", FeatureCategory.CAPTURE, defaultEnabled = true),
        FeatureToggleSpec(ID_ABERRATION_FIX, "Corner Lens Aberration Fix", "Lateral R/B chromatic scaling & corner sharpness recovery", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_PER_LENS_PROFILE, "Per-Lens Favorite Profile Memory", "Remember stock, EV bias & sharpening independently per lens", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_SENSOR_TUNING, "Sensor-Specific Tuning", "Opt into device/sensor tuning (OFF = 100% Universal)", FeatureCategory.CAPTURE),

        // Color, Film & Finishing
        FeatureToggleSpec(ID_AUTO_TONE_LUT, "Auto Tone (AI 3D LUT)", "Image-Adaptive 3D LUT scene enhancement in Gallery", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_LUMINANCE_GRAIN, "Luminance-Weighted Live Grain", "Frame-reseeded organic grain heavier in shadows/midtones", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_MULTI_ZONE_WB, "Multi-Zone Mixed-Lighting WB", "Separate cool-shadow & warm-highlight white balance gains", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_SEMANTIC_LAYERS, "Semantic Layer Finishing", "Clean sky gradients, boost foliage & protect skin texture", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_WAVELET_SHARPEN, "Wavelet Sharpen & Hot-Pixel Clean", "3-scale à trous detail boost + impulse noise filter", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_RETRO_PRESETS, "Retro Film Presets", "Portra, Kodachrome, Velvia, Vision3 & Instant looks", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_STUDIO_PRESETS, "Studio Lighting Presets", "Rembrandt, Butterfly, Split, Rim Glow, High/Low Key & Neon", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_CUSTOM_TONE_JSON, "Custom Tone Profile (.json)", "Shareable JSON look packages for import & export", FeatureCategory.COLOR),

        // Pro Monitors & Video
        FeatureToggleSpec(ID_FOCUS_PEAKING, "Focus Peaking Overlay", "Live Sobel edge peaking on the viewfinder", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_IRE_ZEBRA, "IRE Zebra Clipping", "Striped highlight/shadow clipping monitor on viewfinder", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_IRE_FALSE_COLOR, "IRE False Color", "0–100 IRE cinema exposure zone color overlay", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_WAVEFORM, "Waveform Monitor / RGB Parade", "Floating live Luma Waveform scope on viewfinder", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_FOCUS_RACK_PULL, "Focus Rack-Pull Presets (A/B/C)", "Smooth cubic ease-in-out manual focus transitions", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_GYROFLOW_CSV, "Gyroflow .gcsv Logging", "Log IMU gyro/accel sidecars for post stabilization", FeatureCategory.MONITORS),

        // Gallery & AI
        FeatureToggleSpec(ID_EDIT_VERSIONS, "Saved Edit Versions", "Named non-destructive A/B edit snapshots per photo", FeatureCategory.GALLERY, defaultEnabled = true),
        FeatureToggleSpec(ID_LOCAL_MASKS, "Local Adjustment Masks", "Brush/Radial/Linear/Luminance/Subject masks with undo/redo", FeatureCategory.GALLERY, defaultEnabled = true),
        FeatureToggleSpec(ID_EXIF_CLIPPING, "EXIF Clipping & DR Stats", "Per-channel R/G/B clip % & estimated EV dynamic range", FeatureCategory.GALLERY, defaultEnabled = true),
        FeatureToggleSpec(ID_ONNX_NIGHT_SR, "ONNX Night-to-Day & 4× SR", "Hardware-accelerated ONNX Runtime models in Gallery", FeatureCategory.GALLERY),
        FeatureToggleSpec(ID_CRASH_DIAGNOSTICS, "Auto Crash Diagnostics", "Auto-save fatal stack traces to Settings → Crash Diagnostics", FeatureCategory.GALLERY, defaultEnabled = true),

        // Novel Computational & Concert Mode
        FeatureToggleSpec(ID_CONCERT_MODE, "Concert Mode", "Spotlight EV guard, anti-flicker shutter, bass pad/limiter & stealth dim HUD", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_SNIPER_SHUTTER, "Sniper Stillness Shutter", "Fires at the exact gyro stillness minimum between pulse/breath beats", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_MICRO_TREMOR_SR, "Micro-Tremor Pixel-Shift", "Uses natural hand tremor (0.25–0.75 px) for true sub-pixel burst SR", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_ROLLING_SHUTTER_DESKEW, "Synthetic Global Shutter Deskew", "Straightens leaning verticals using per-row gyro readout compensation", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_ACOUSTIC_TRANSIENT, "Acoustic Transient & Wind Guard", "Trigger on clap/splash/thunder peaks & detect tripod wind shake", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_FLICKER_PHASE_LOCK, "Flicker Phase Lock (Anti-Band)", "Detects 50/60/100/120/240 Hz LED banding & locks safe shutter speed", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_SOFTWARE_CPL, "Software CPL Glare Filter", "Suppresses glass & water reflections from micro-tilted burst frames", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_DUAL_LIGHT_WB, "Dual-Light WB Mixer", "Balance mismatched warm/cool indoor lighting across shadows & highlights", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_VIRTUAL_ND_BRUSH, "Virtual ND Motion Brush", "Variance-gated long exposure: silky motion, crisp static subjects", FeatureCategory.GALLERY),
        FeatureToggleSpec(ID_GHOST_GUIDE, "Ghost Guide Re-Photography", "Onion-skin reference overlay with live edge-match alignment score", FeatureCategory.MONITORS),
        FeatureToggleSpec(ID_FILM_CLONER, "Film Stock LUT Cloner", "Generate a custom .cube 3D LUT from any favorite photo in Gallery", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_ZONE_TRAP_FOCUS, "Zone-Trap Focus Shutter", "Auto-fires when a subject crosses your locked manual focus plane", FeatureCategory.CAPTURE),
        FeatureToggleSpec(ID_DARKROOM_ROLL, "Zero-Spoil Darkroom Roll", "Shoot a sealed 12/24/36-frame roll and develop the contact sheet at once", FeatureCategory.CAPTURE),

        // Open-Source Color & Non-Destructive Upgrades
        FeatureToggleSpec(ID_RAW_ALCHEMY_LOG_LUT, "Log-LUT-to-RAW Bridge (Raw-Alchemy)", "Apply S-Log3 / F-Log2 / C-Log / V-Log / LogC3 LUTs accurately to RAW", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_XMP_PRESET_IMPORT, "Lightroom .xmp Preset Importer", "Import EmulsionPresets / ACR .xmp film recipes directly", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_CHROMACAL_CCM, "ColorChecker CCM Calibrator", "Fit D65-neutral 3×3 CCMs from reference color patches (Chromacal)", FeatureCategory.COLOR),
        FeatureToggleSpec(ID_CAMERA_COLOR_MATCH, "Camera Color Matcher", "Match photo colors across camera bodies (Sony/Fuji/Leica/Canon)", FeatureCategory.GALLERY),
        FeatureToggleSpec(ID_RAPIDRAW_EDIT_STACK, "Non-Destructive Edit Stack", "RapidRAW-style undo/redo replay stack for Gallery edits", FeatureCategory.GALLERY),
        FeatureToggleSpec(ID_CUSTOM_ENGINE_STUDIO, "Custom Engine Calibration Studio", "Build, save & export your own rendering engine as .cube 3D LUT or JSON", FeatureCategory.COLOR, defaultEnabled = true),
        FeatureToggleSpec(ID_PRO_VIDEO_LOG_HUD, "Video Edge HUD (L/R Meter & Time)", "Native L/R stereo meter & remaining recording time in Video mode (Log LUTs live in LUTs -> Log, 48/100 fps in Video FPS)", FeatureCategory.MONITORS, defaultEnabled = true),
        FeatureToggleSpec(ID_STEREO_AUDIO_HUD, "Live Stereo Audio Meter (L/R)", "Compact left-edge L/R dBFS bars during video capture", FeatureCategory.MONITORS, defaultEnabled = true),
        FeatureToggleSpec(ID_VIDEO_REMAINING_TIME, "Live Recording Time Remaining", "Storage-aware minutes/hours left badge in video mode", FeatureCategory.MONITORS, defaultEnabled = true),
        FeatureToggleSpec(ID_VIDEO_TUNING, "Video Image Tuning (Sharpen / Noise / Tone)", "Full control over video sharpening, luma/chroma NR, contrast, saturation & ISP modes", FeatureCategory.MONITORS, defaultEnabled = true),
        FeatureToggleSpec(ID_NIGHT_MODE, "Universal Night Mode (Night Sight)", "Gyro-adaptive burst, ISO splitting, highlight guard & Astro mode for every phone", FeatureCategory.CAPTURE, defaultEnabled = false),
        FeatureToggleSpec(ID_NIGHT_ADVANCED_STACK, "Night Mode Pro Stack (PMN/HDR+/Astro)", "Dark-shading fix, pyramid anti-ghost align, star drift tracking & bilateral tone lift", FeatureCategory.CAPTURE, defaultEnabled = true),
    )

    private val _states = MutableStateFlow(ALL_FEATURES.associate { it.id to it.defaultEnabled })
    val states: StateFlow<Map<String, Boolean>> = _states.asStateFlow()

    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    fun setSheetOpen(open: Boolean) {
        _sheetOpen.value = open
    }

    private val _calibrateOpen = MutableStateFlow(false)
    val calibrateOpen: StateFlow<Boolean> = _calibrateOpen.asStateFlow()

    fun setCalibrateOpen(open: Boolean) {
        _calibrateOpen.value = open
    }

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            SensorSpecificTuningState.ensureLoaded(context)
            ConcertModeProfile.ensureLoaded(context)
            val sensorOn = SensorSpecificTuningState.enabled.value
            val map = ALL_FEATURES.associate { spec ->
                spec.id to when (spec.id) {
                    ID_SENSOR_TUNING -> sensorOn
                    ID_CONCERT_MODE -> ConcertModeProfile.config.value.enabled
                    else -> prefs.getBoolean(spec.id, spec.defaultEnabled)
                }
            }
            _states.value = map
            loaded = true
        }
    }

    fun isEnabled(id: String): Boolean = _states.value[id] ?: false

    fun setEnabled(context: Context, id: String, enabled: Boolean) {
        ensureLoaded(context)
        _states.update { it + (id to enabled) }
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(id, enabled)
                .apply()
        }
        syncLiveSideEffects(context, id, enabled)
    }

    fun resetAllOff(context: Context) {
        ensureLoaded(context)
        val updated = ALL_FEATURES.associate { it.id to false }
        _states.value = updated
        runCatching {
            val editor = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            ALL_FEATURES.forEach { editor.putBoolean(it.id, false) }
            editor.apply()
        }
        ALL_FEATURES.forEach { syncLiveSideEffects(context, it.id, false) }
    }

    private fun syncLiveSideEffects(context: Context, id: String, enabled: Boolean) {
        when (id) {
            ID_FOCUS_PEAKING -> {
                val cur = ProAssistState.config.value.peakingStyle
                if (enabled && !cur.isEnabled) {
                    ProAssistState.setPeakingStyle(FocusPeakingStyle.CLASSIC_FINE)
                } else if (!enabled && cur.isEnabled) {
                    ProAssistState.setPeakingStyle(FocusPeakingStyle.OFF)
                }
            }
            ID_IRE_ZEBRA -> {
                val ire = ProAssistState.config.value.ireSettings
                ProAssistState.setIreSettings(ire.copy(enabled = enabled))
            }
            ID_IRE_FALSE_COLOR -> {
                val ire = ProAssistState.config.value.ireSettings
                ProAssistState.setIreSettings(ire.copy(falseColorEnabled = enabled))
            }
            ID_WAVEFORM -> {
                val mode = ProAssistState.config.value.waveformMode
                if (enabled && mode == WaveformMonitorRenderer.Mode.OFF) {
                    ProAssistState.setWaveformMode(WaveformMonitorRenderer.Mode.LUMA)
                } else if (!enabled && mode != WaveformMonitorRenderer.Mode.OFF) {
                    ProAssistState.setWaveformMode(WaveformMonitorRenderer.Mode.OFF)
                }
            }
            ID_MULTIPLE_EXPOSURE -> {
                ProAssistState.setMultipleExposureEnabled(enabled)
            }
            ID_SENSOR_TUNING -> {
                SensorSpecificTuningState.setEnabled(context, enabled)
            }
            ID_CONCERT_MODE -> {
                ConcertModeProfile.setEnabled(enabled)
                ConcertModeProfile.persist(context)
            }
            ID_GHOST_GUIDE -> {
                GhostGuideOverlayState.setEnabled(enabled)
            }
            ID_ZONE_TRAP_FOCUS -> {
                if (!enabled) ZoneTrapFocusController.disarm() else ZoneTrapFocusController.arm()
            }
            ID_DARKROOM_ROLL -> {
                if (enabled && DarkroomRollManager.activeRoll.value == null) {
                    DarkroomRollManager.startNewRoll(filmStockId = "default")
                }
            }
        }
    }
}
