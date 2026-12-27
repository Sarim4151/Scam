package com.hinnka.mycamera.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Dedicated Concert Mode settings & scene presets for filming and shooting live music.
 *
 * Designed to prevent the most common concert ruins: blown-out stage spotlights,
 * purple/magenta LED clipping, rolling-shutter banding, distorted bass audio, focus
 * hunting in fog/lasers, and blinding screen glow disturbing people behind you.
 */
object ConcertModeProfile {

    enum class VenuePreset(
        val id: String,
        val label: String,
        val description: String,
        val evBias: Float,
        val maxIso: Int,
        val lockedShutterDenom: Int, // 0 = auto
        val whiteBalanceKelvin: Int,
        val targetFps: Int,
        val audioHighPassHz: Int,
        val audioPadDb: Int,
        val spotlightHighlightGuard: Boolean,
        val stealthDimUi: Boolean,
        val lockFocusHint: Boolean,
    ) {
        INDOOR_ARENA(
            id = "indoor_arena",
            label = "Indoor Arena",
            description = "Anti-flicker 1/120s, −1.3 EV spotlight protection, tight audio pad",
            evBias = -1.3f,
            maxIso = 1600,
            lockedShutterDenom = 120,
            whiteBalanceKelvin = 4200,
            targetFps = 30,
            audioHighPassHz = 120,
            audioPadDb = -12,
            spotlightHighlightGuard = true,
            stealthDimUi = true,
            lockFocusHint = true,
        ),
        OUTDOOR_FESTIVAL(
            id = "outdoor_festival",
            label = "Outdoor Festival",
            description = "Balanced −0.7 EV, 60 fps smooth motion, wind/bass cut",
            evBias = -0.7f,
            maxIso = 3200,
            lockedShutterDenom = 60,
            whiteBalanceKelvin = 4800,
            targetFps = 60,
            audioHighPassHz = 150,
            audioPadDb = -10,
            spotlightHighlightGuard = true,
            stealthDimUi = false,
            lockFocusHint = false,
        ),
        LASER_STROBE(
            id = "laser_strobe",
            label = "Laser & Strobe",
            description = "Fast 1/240s shutter to tame strobes, strong highlight guard",
            evBias = -1.7f,
            maxIso = 1200,
            lockedShutterDenom = 240,
            whiteBalanceKelvin = 4000,
            targetFps = 60,
            audioHighPassHz = 130,
            audioPadDb = -14,
            spotlightHighlightGuard = true,
            stealthDimUi = true,
            lockFocusHint = true,
        ),
        ACOUSTIC_CLUB(
            id = "acoustic_club",
            label = "Acoustic / Dim Club",
            description = "Warm 3400K WB, gentle −0.5 EV, open audio dynamics",
            evBias = -0.5f,
            maxIso = 6400,
            lockedShutterDenom = 50,
            whiteBalanceKelvin = 3400,
            targetFps = 24,
            audioHighPassHz = 80,
            audioPadDb = -6,
            spotlightHighlightGuard = true,
            stealthDimUi = true,
            lockFocusHint = true,
        ),
    }

    data class Config(
        val enabled: Boolean = false,
        val preset: VenuePreset = VenuePreset.INDOOR_ARENA,
        val evBias: Float = VenuePreset.INDOOR_ARENA.evBias,
        val maxIso: Int = VenuePreset.INDOOR_ARENA.maxIso,
        val lockedShutterDenom: Int = VenuePreset.INDOOR_ARENA.lockedShutterDenom,
        val antiFlickerHz: Float = 60f,
        val whiteBalanceKelvin: Int = VenuePreset.INDOOR_ARENA.whiteBalanceKelvin,
        val targetFps: Int = VenuePreset.INDOOR_ARENA.targetFps,
        val audioHighPassHz: Int = VenuePreset.INDOOR_ARENA.audioHighPassHz,
        val audioPadDb: Int = VenuePreset.INDOOR_ARENA.audioPadDb,
        val audioLimiterEnabled: Boolean = true,
        val spotlightHighlightGuard: Boolean = true,
        val stealthDimUi: Boolean = true,
        val stealthDimAlpha: Float = 0.28f,
        val lockFocusEnabled: Boolean = true,
        val keepScreenAwake: Boolean = true,
        val gyroStabilizationPreferred: Boolean = true,
    )

    private val _config = MutableStateFlow(Config())
    val config: StateFlow<Config> = _config.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _config.value = _config.value.copy(enabled = enabled)
    }

    fun applyPreset(preset: VenuePreset) {
        _config.value = _config.value.copy(
            enabled = true,
            preset = preset,
            evBias = preset.evBias,
            maxIso = preset.maxIso,
            lockedShutterDenom = preset.lockedShutterDenom,
            whiteBalanceKelvin = preset.whiteBalanceKelvin,
            targetFps = preset.targetFps,
            audioHighPassHz = preset.audioHighPassHz,
            audioPadDb = preset.audioPadDb,
            spotlightHighlightGuard = preset.spotlightHighlightGuard,
            stealthDimUi = preset.stealthDimUi,
            lockFocusEnabled = preset.lockFocusHint,
        )
    }

    fun update(transform: (Config) -> Config) {
        _config.value = transform(_config.value)
    }

    /**
     * Snaps the concert shutter speed to the nearest safe multiple of [flickerHz].
     */
    fun applyDetectedFlicker(flickerHz: Float) {
        if (flickerHz <= 0f) return
        val cur = _config.value
        val safeDenom = FlickerPhaseLock.nearestSafeDenominator(flickerHz, cur.lockedShutterDenom)
        _config.value = cur.copy(antiFlickerHz = flickerHz, lockedShutterDenom = safeDenom)
    }
}
