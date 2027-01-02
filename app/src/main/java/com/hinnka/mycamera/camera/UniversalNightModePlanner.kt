package com.hinnka.mycamera.camera

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Universal, device-agnostic Night Mode planner that works cleanly across every Android phone
 * (from LIMITED/LEGACY YUV-only devices up to FULL/LEVEL_3 RAW_SENSOR flagships).
 *
 * Implements the core Google HDR+ / Night Sight low-light strategy:
 * - Adaptive gyro stability tiering (Tripod Ultra / Handheld Balanced / Moving Anti-Blur)
 * - Total-exposure-conserving ISO/shutter splitting (trades safe shutter for lower ISO SNR)
 * - Under-exposure Highlight Guard for streetlights/neon signs
 * - Universal RAW vs YUV/JPEG graceful fallback (never crashes on non-RAW phones)
 */
object UniversalNightModePlanner {
    private const val PREFS_NAME = "universal_night_mode_prefs"

    enum class SceneMode(val label: String, val subtitle: String) {
        AUTO("Auto", "Gyro-adaptive"),
        HANDHELD("Handheld", "Anti-blur burst"),
        TRIPOD("Tripod", "Clean long frames"),
        ASTRO("Astro", "Stars & outlier clip"),
    }

    enum class StabilityTier(val label: String) {
        TRIPOD_ULTRA("Tripod Still"),
        HANDHELD_STEADY("Handheld Steady"),
        MOVING_FAST("Moving · Anti-Blur"),
    }

    enum class NightToneStyle(val label: String) {
        TRUE_NIGHT("True Night"),
        BALANCED("Balanced"),
        BRIGHT("Bright Lift"),
    }

    data class NightStackProgress(
        val active: Boolean = false,
        val currentFrame: Int = 0,
        val totalFrames: Int = 0,
    )

    data class DeviceConstraints(
        val supportsRaw: Boolean = true,
        val hasOis: Boolean = false,
        val minExposureNs: Long = 100_000L,
        val maxExposureNs: Long = 1_000_000_000L,
        val minIso: Int = 50,
        val maxIso: Int = 6400,
        val focalLength35mm: Float = 26f,
    )

    data class NightModeConfig(
        val enabled: Boolean = false,
        val sceneMode: SceneMode = SceneMode.AUTO,
        val shadowCleanStrength: Float = 0.72f,
        val highlightGuard: Boolean = true,
        val chromaCleanup: Boolean = true,
        val darkFrameSubtraction: Boolean = true,
        val redNightUi: Boolean = false,
        val darkShadingCorrection: Boolean = true,
        val motionRejectAlign: Boolean = true,
        val starFieldAlign: Boolean = true,
        val bilateralLocalTone: Boolean = true,
        val darkCurrentHotPixelClean: Boolean = true,
        val wienerFrequencyDenoise: Boolean = true,
        val astroLightPollutionReject: Boolean = true,
        val psfStarDeconvolution: Boolean = true,
        val toneStyle: NightToneStyle = NightToneStyle.BALANCED,
        val lightTrailComposite: Boolean = false,
        val infinityFocusLock: Boolean = false,
        val moonModeEnabled: Boolean = false,
        val antiOrangeWb: Boolean = true,
        val autoAiNightV3: Boolean = true,
        val toneMapStrength: Float = 0.28f,
        val shadowsLift: Float = 0.65f,
        val highlightGuardStrength: Float = 0.70f,
        val saliencyFaceAeEnabled: Boolean = true,
    )

    data class NightModePlan(
        val tier: StabilityTier,
        val frameCount: Int,
        val shutterNs: Long,
        val iso: Int,
        val evBias: Float,
        val isoReductionFactor: Float,
        val usesRawPipeline: Boolean,
        val enableSigmaOutlierClip: Boolean,
        val enableChromaDenoise: Boolean,
    ) {
        val shutterDisplay: String
            get() {
                val sec = shutterNs / 1_000_000_000.0
                return if (sec >= 0.5) {
                    String.format(java.util.Locale.US, "%.1fs", sec)
                } else {
                    val denom = max(1, (1.0 / max(sec, 1e-6)).roundToInt())
                    "1/${denom}s"
                }
            }
    }

    private val _config = MutableStateFlow(NightModeConfig())
    val config: StateFlow<NightModeConfig> = _config.asStateFlow()

    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    private val _stackProgress = MutableStateFlow(NightStackProgress())
    val stackProgress: StateFlow<NightStackProgress> = _stackProgress.asStateFlow()

    @Volatile
    private var _cancelStackRequested: Boolean = false

    fun requestCancelStack() {
        _cancelStackRequested = true
    }

    fun clearCancelStack() {
        _cancelStackRequested = false
    }

    fun isCancelStackRequested(): Boolean = _cancelStackRequested

    fun updateStackProgress(active: Boolean, current: Int, total: Int) {
        if (!active) _cancelStackRequested = false
        _stackProgress.value = NightStackProgress(active, current, total)
    }

    fun setSheetOpen(open: Boolean) {
        _sheetOpen.value = open
    }

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val modeName = prefs.getString("scene_mode", SceneMode.AUTO.name)
            val mode = SceneMode.entries.firstOrNull { it.name == modeName } ?: SceneMode.AUTO
            val toneName = prefs.getString("tone_style", NightToneStyle.BALANCED.name)
            val tone = NightToneStyle.entries.firstOrNull { it.name == toneName } ?: NightToneStyle.BALANCED
            _config.value = NightModeConfig(
                // Always start a fresh app launch outside Night Mode so Night settings/badges never leak
                // into Photo/Pro/Video/Macro tabs after closing the app while on the Night tab.
                // All user Night preferences (scene mode, sliders, AI boost, etc.) remain persisted.
                enabled = false,
                sceneMode = mode,
                shadowCleanStrength = prefs.getFloat("shadow_clean", 0.72f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.72f,
                highlightGuard = prefs.getBoolean("highlight_guard", true),
                chromaCleanup = prefs.getBoolean("chroma_cleanup", true),
                darkFrameSubtraction = prefs.getBoolean("dark_frame", true),
                redNightUi = prefs.getBoolean("red_night_ui", false),
                darkShadingCorrection = prefs.getBoolean("dark_shading", true),
                motionRejectAlign = prefs.getBoolean("motion_reject", true),
                starFieldAlign = prefs.getBoolean("star_align", true),
                bilateralLocalTone = prefs.getBoolean("bilateral_tone", true),
                darkCurrentHotPixelClean = prefs.getBoolean("dark_current_hot_pixel", true),
                wienerFrequencyDenoise = prefs.getBoolean("wiener_denoise", true),
                astroLightPollutionReject = prefs.getBoolean("light_pollution_reject", true),
                psfStarDeconvolution = prefs.getBoolean("psf_star_deconv", true),
                toneStyle = tone,
                lightTrailComposite = prefs.getBoolean("light_trail", false),
                infinityFocusLock = prefs.getBoolean("infinity_focus", false),
                moonModeEnabled = prefs.getBoolean("moon_mode", false),
                antiOrangeWb = prefs.getBoolean("anti_orange_wb", true),
                autoAiNightV3 = prefs.getBoolean("auto_ai_night_v3", true),
                toneMapStrength = prefs.getFloat("tone_map_strength", 0.28f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.28f,
                shadowsLift = prefs.getFloat("shadows_lift", 0.65f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.65f,
                highlightGuardStrength = prefs.getFloat("highlight_guard_strength", 0.70f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.70f,
                saliencyFaceAeEnabled = prefs.getBoolean("saliency_face_ae", true),
            )
            prefs.edit().putBoolean("enabled", false).apply()
            loaded = true
        }
    }

    fun update(context: Context, transform: (NightModeConfig) -> NightModeConfig) {
        ensureLoaded(context)
        var next = _config.value
        synchronized(this) {
            next = transform(_config.value).let {
                it.copy(
                    shadowCleanStrength = it.shadowCleanStrength.takeIf { v -> v.isFinite() }?.coerceIn(0f, 1f) ?: 0.72f,
                    toneMapStrength = it.toneMapStrength.takeIf { v -> v.isFinite() }?.coerceIn(0f, 1f) ?: 0.28f,
                    shadowsLift = it.shadowsLift.takeIf { v -> v.isFinite() }?.coerceIn(0f, 1f) ?: 0.65f,
                    highlightGuardStrength = it.highlightGuardStrength.takeIf { v -> v.isFinite() }?.coerceIn(0f, 1f) ?: 0.70f,
                )
            }
            _config.value = next
        }
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("enabled", next.enabled)
                .putString("scene_mode", next.sceneMode.name)
                .putFloat("shadow_clean", next.shadowCleanStrength)
                .putBoolean("highlight_guard", next.highlightGuard)
                .putBoolean("chroma_cleanup", next.chromaCleanup)
                .putBoolean("dark_frame", next.darkFrameSubtraction)
                .putBoolean("red_night_ui", next.redNightUi)
                .putBoolean("dark_shading", next.darkShadingCorrection)
                .putBoolean("motion_reject", next.motionRejectAlign)
                .putBoolean("star_align", next.starFieldAlign)
                .putBoolean("bilateral_tone", next.bilateralLocalTone)
                .putBoolean("dark_current_hot_pixel", next.darkCurrentHotPixelClean)
                .putBoolean("wiener_denoise", next.wienerFrequencyDenoise)
                .putBoolean("light_pollution_reject", next.astroLightPollutionReject)
                .putBoolean("psf_star_deconv", next.psfStarDeconvolution)
                .putString("tone_style", next.toneStyle.name)
                .putBoolean("light_trail", next.lightTrailComposite)
                .putBoolean("infinity_focus", next.infinityFocusLock)
                .putBoolean("moon_mode", next.moonModeEnabled)
                .putBoolean("anti_orange_wb", next.antiOrangeWb)
                .putBoolean("auto_ai_night_v3", next.autoAiNightV3)
                .putFloat("tone_map_strength", next.toneMapStrength)
                .putFloat("shadows_lift", next.shadowsLift)
                .putFloat("highlight_guard_strength", next.highlightGuardStrength)
                .putBoolean("saliency_face_ae", next.saliencyFaceAeEnabled)
                .apply()
        }
    }

    /**
     * Computes an exact exposure-conserving Night Sight capture plan for any device.
     * Falls back gracefully to YUV/JPEG multi-frame burst when [DeviceConstraints.supportsRaw] is false.
     */
    fun computePlan(
        config: NightModeConfig,
        motion: NightSightPipeline.MotionState,
        device: DeviceConstraints = DeviceConstraints(),
        autoExposureNs: Long = 33_333_333L,
        autoIso: Int = 1600,
    ): NightModePlan {
        if (config.moonModeEnabled) {
            return NightModePlan(
                tier = StabilityTier.TRIPOD_ULTRA,
                frameCount = if (device.supportsRaw) 6 else 4,
                shutterNs = (4_000_000L).coerceIn(device.minExposureNs, device.maxExposureNs), // ~1/250s
                iso = 100.coerceIn(device.minIso, device.maxIso),
                evBias = -2.0f,
                isoReductionFactor = (autoIso.toFloat() / 100f).coerceAtLeast(1f),
                usesRawPipeline = device.supportsRaw,
                enableSigmaOutlierClip = true,
                enableChromaDenoise = config.chromaCleanup,
            )
        }

        val tier = when (config.sceneMode) {
            SceneMode.TRIPOD, SceneMode.ASTRO -> StabilityTier.TRIPOD_ULTRA
            SceneMode.HANDHELD -> if (motion.smoothedRadPerSec > 0.14f) StabilityTier.MOVING_FAST else StabilityTier.HANDHELD_STEADY
            SceneMode.AUTO -> when {
                motion.isTripodStill -> StabilityTier.TRIPOD_ULTRA
                motion.smoothedRadPerSec > 0.12f -> StabilityTier.MOVING_FAST
                else -> StabilityTier.HANDHELD_STEADY
            }
        }

        // Real GCam-style shutter ceilings: push shutter LONGER to gather photons and slash ISO noise!
        val focalSafe = max(24f, device.focalLength35mm)
        val reciprocalNs = (1_000_000_000.0 / focalSafe).toLong()
        val oisBonus = if (device.hasOis) 6.5 else 2.2
        val maxShutterNs = when {
            config.sceneMode == SceneMode.ASTRO -> min(device.maxExposureNs, 16_000_000_000L) // up to 16s/frame (GCam Astro)
            tier == StabilityTier.TRIPOD_ULTRA -> min(device.maxExposureNs, 4_000_000_000L)   // up to 4s/frame
            tier == StabilityTier.HANDHELD_STEADY -> min(device.maxExposureNs, (reciprocalNs * oisBonus).toLong().coerceIn(125_000_000L, 1_000_000_000L)) // up to 1.0s handheld with OIS
            else -> min(device.maxExposureNs, (reciprocalNs * 2.0).toLong().coerceIn(50_000_000L, 200_000_000L))
        }.coerceAtLeast(device.minExposureNs)

        val rawBaseExpNs = autoExposureNs.coerceIn(device.minExposureNs, device.maxExposureNs)
        val rawBaseIso = autoIso.coerceIn(device.minIso, device.maxIso)

        // Subtle Highlight Guard so streetlights stay intact while shadows gather real photons
        val evBias = if (config.highlightGuard) {
            when (tier) {
                StabilityTier.TRIPOD_ULTRA -> -0.25f
                StabilityTier.HANDHELD_STEADY -> -0.33f
                StabilityTier.MOVING_FAST -> -0.20f
            }
        } else {
            0.35f
        }
        val evScale = Math.pow(2.0, evBias.toDouble())
        val lightBoost = when {
            config.sceneMode == SceneMode.ASTRO -> 8.0
            tier == StabilityTier.TRIPOD_ULTRA -> 5.0
            tier == StabilityTier.HANDHELD_STEADY -> 3.5
            else -> 2.0
        }
        val totalExposureBudget = rawBaseExpNs.toDouble() * rawBaseIso.toDouble() * evScale * lightBoost

        // GCam Exposure/ISO splitting: actually PUSH shutter UP toward maxShutterNs (not coerceAtMost autoExp!)
        // so the sensor gathers 4x-12x more real photons while slashing ISO shot & read noise.
        val targetShutterNs = maxShutterNs.coerceIn(device.minExposureNs, device.maxExposureNs)
        val splitIso = (totalExposureBudget / max(targetShutterNs.toDouble(), 1.0))
            .roundToInt()
            .coerceIn(device.minIso, device.maxIso)
        val isoFactor = (rawBaseIso.toFloat() / max(splitIso, 1).toFloat()).coerceAtLeast(1.0f)

        val frameCount = when {
            config.sceneMode == SceneMode.ASTRO -> if (device.supportsRaw) 15 else 10
            tier == StabilityTier.TRIPOD_ULTRA -> if (device.supportsRaw) 15 else 10
            tier == StabilityTier.HANDHELD_STEADY -> if (device.supportsRaw) 15 else 8
            else -> if (device.supportsRaw) 8 else 5
        }

        return NightModePlan(
            tier = tier,
            frameCount = frameCount,
            shutterNs = targetShutterNs,
            iso = splitIso,
            evBias = evBias,
            isoReductionFactor = isoFactor,
            usesRawPipeline = device.supportsRaw,
            enableSigmaOutlierClip = config.sceneMode == SceneMode.ASTRO || tier == StabilityTier.TRIPOD_ULTRA,
            enableChromaDenoise = config.chromaCleanup,
        )
    }
}
