package com.hinnka.mycamera.camera

import kotlin.math.roundToInt

/** Device-neutral exposure allocation. No model names, fixed black levels, or sensor matrices. */
internal object NightExposurePolicy {
    data class Target(val iso: Int, val exposureNs: Long)
    fun choose(iso: Int, exposureNs: Long, minimumIso: Int, maximumIso: Int,
               minimumExposureNs: Long, maximumExposureNs: Long, ceilingNs: Long): Target {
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
}
