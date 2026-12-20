package com.hinnka.mycamera.camera

import com.hinnka.mycamera.camera.DeviceCapabilityProfile
import kotlin.math.roundToInt

/** Device-neutral exposure allocation. No model names, fixed black levels, or sensor matrices. */
internal object NightExposurePolicy {
    data class Target(
        val iso: Int,
        val exposureNs: Long,
        val frameCount: Int = 1,
        val tripodMode: Boolean = false,
    )

    private const val ONE_SECOND_NS = 1_000_000_000L
    private const val HANDHELD_MIN_NS = ONE_SECOND_NS / 15L // 1/15s
    private const val HANDHELD_MAX_NS = ONE_SECOND_NS / 3L  // 1/3s
    private const val TRIPOD_MIN_NS = ONE_SECOND_NS         // 1s
    private const val TRIPOD_MAX_NS = 4L * ONE_SECOND_NS    // 4s

    fun choose(
        iso: Int,
        exposureNs: Long,
        minimumIso: Int,
        maximumIso: Int,
        minimumExposureNs: Long,
        maximumExposureNs: Long,
        ceilingNs: Long,
    ): Target {
        require(iso > 0 && exposureNs > 0 && minimumIso > 0 && maximumIso >= minimumIso)
        require(minimumExposureNs > 0 && maximumExposureNs >= minimumExposureNs)
        val upper = maxOf(exposureNs, ceilingNs).coerceIn(minimumExposureNs, maximumExposureNs)
        // Lengthen exposure only when doing so lowers ISO. Keep the metered exposure product:
        // a scene-independent brightness boost would clip lamps and conceal capture mistakes.
        val needed = (exposureNs.toDouble() * iso / minimumIso).coerceAtMost(upper.toDouble())
        val shutter = maxOf(exposureNs.coerceAtMost(upper), needed.toLong()).coerceIn(minimumExposureNs, upper)
        val sensitivity = (iso.toDouble() * exposureNs / shutter).roundToInt().coerceIn(minimumIso, maximumIso)
        return Target(sensitivity, shutter)
    }

    /**
     * Gyro-aware Night/Astro exposure planner:
     * - Handheld moving: shorter exposures (1/15s–1/3s) × more frames (capped by [DeviceCapabilityProfile])
     * - Tripod still: longer exposures (1s–4s, capped by lens [maximumExposureNs]) × fewer/deeper frames
     */
    fun chooseGyroAware(
        iso: Int,
        exposureNs: Long,
        minimumIso: Int,
        maximumIso: Int,
        minimumExposureNs: Long,
        maximumExposureNs: Long,
        isTripodStill: Boolean,
        isAstro: Boolean = false,
    ): Target {
        val dynamicCap = DeviceCapabilityProfile.current()?.dynamicMaxRawBurstFrames ?: 8
        val ceilingNs = if (isTripodStill || isAstro) {
            TRIPOD_MAX_NS.coerceAtMost(maximumExposureNs)
        } else {
            HANDHELD_MAX_NS.coerceAtMost(maximumExposureNs)
        }
        val floorNs = if (isTripodStill || isAstro) {
            TRIPOD_MIN_NS.coerceAtMost(ceilingNs)
        } else {
            HANDHELD_MIN_NS.coerceAtMost(ceilingNs)
        }
        val base = choose(
            iso = iso,
            exposureNs = exposureNs.coerceAtLeast(floorNs),
            minimumIso = minimumIso,
            maximumIso = maximumIso,
            minimumExposureNs = minimumExposureNs,
            maximumExposureNs = maximumExposureNs,
            ceilingNs = ceilingNs,
        )
        val targetFrames = if (isAstro) {
            dynamicCap.coerceIn(4, 15)
        } else if (isTripodStill) {
            dynamicCap.coerceIn(3, 8)
        } else {
            dynamicCap.coerceIn(5, 12)
        }
        return base.copy(
            frameCount = targetFrames,
            tripodMode = isTripodStill,
        )
    }
}
