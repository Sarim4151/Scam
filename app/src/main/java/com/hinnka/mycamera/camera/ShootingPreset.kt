package com.hinnka.mycamera.camera

/** Ordinary-photo settings recipes, separate from multi-frame sequence modes. */
enum class ShootingPreset { STANDARD, STREET, ACTION, LANDSCAPE, MACRO, STAGE,
    CONCERT, FOOD, DOCUMENT, BACKLIT, SUNSET }

object ShootingPresetPolicy {
    data class Plan(val shutterNs: Long?, val metering: MeteringMode,
                    val focusDistanceDiopters: Float? = null,
                    val exposureCompensationEv: Float = 0f,
                    val autoWhiteBalance: Boolean = false)

    /** Do not label a clamped shutter as the requested preset speed. */
    fun plan(preset: ShootingPreset, manualSupported: Boolean,
             minimumShutterNs: Long, maximumShutterNs: Long,
             minimumFocusDistance: Float = 0f,
             supportsPointMetering: Boolean = false,
             hasDedicatedMacroLens: Boolean = false): Plan? {
        if (preset in setOf(ShootingPreset.STAGE, ShootingPreset.CONCERT,
                ShootingPreset.FOOD, ShootingPreset.DOCUMENT, ShootingPreset.SUNSET) &&
            !supportsPointMetering) return null
        // Require a movable lens, then let autofocus find the subject within its range.
        if (preset == ShootingPreset.MACRO && !hasDedicatedMacroLens &&
            (!minimumFocusDistance.isFinite() || minimumFocusDistance <= 0f)) return null
        val shutter = when (preset) {
            ShootingPreset.STREET, ShootingPreset.CONCERT -> 4_000_000L
            ShootingPreset.ACTION -> 1_000_000L
            else -> null
        }
        if (shutter != null && (!manualSupported || minimumShutterNs <= 0L ||
                maximumShutterNs < minimumShutterNs || shutter !in minimumShutterNs..maximumShutterNs)) return null
        val metering = when (preset) {
            ShootingPreset.LANDSCAPE, ShootingPreset.STAGE, ShootingPreset.CONCERT,
            ShootingPreset.SUNSET -> MeteringMode.HIGHLIGHT_PRIORITY
            ShootingPreset.MACRO -> if (supportsPointMetering) MeteringMode.CENTER_WEIGHTED
                else MeteringMode.SYSTEM_DEFAULT
            ShootingPreset.FOOD, ShootingPreset.DOCUMENT -> MeteringMode.CENTER_WEIGHTED
            else -> MeteringMode.SYSTEM_DEFAULT
        }
        val compensationEv = when (preset) {
            ShootingPreset.STAGE, ShootingPreset.CONCERT -> -0.7f
            ShootingPreset.FOOD, ShootingPreset.DOCUMENT -> 0.3f
            ShootingPreset.BACKLIT -> 0.7f
            ShootingPreset.SUNSET -> -0.3f
            else -> 0f
        }
        return Plan(shutter, metering, exposureCompensationEv = compensationEv, autoWhiteBalance =
            preset in setOf(ShootingPreset.STAGE, ShootingPreset.CONCERT, ShootingPreset.FOOD,
                ShootingPreset.DOCUMENT, ShootingPreset.BACKLIT, ShootingPreset.SUNSET))
    }
}
