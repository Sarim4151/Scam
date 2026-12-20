package com.hinnka.mycamera.camera

/**
 * Portrait Virtual Aperture, Front Screen Fill Light, and Studio/Beauty Dish Lighting presets,
 * hooking cleanly into existing bokeh aperture controls.
 */
enum class PortraitLightingPreset(
    val label: String,
    val defaultAperture: Float,
    val warmthOffset: Float,
    val keyFillStrength: Float,
) {
    NATURAL("Natural", 2.8f, 0.0f, 0.0f),
    BEAUTY_DISH("Beauty Dish", 2.2f, 0.08f, 0.45f),
    STUDIO_SOFT("Studio Soft", 2.4f, 0.04f, 0.35f),
    CONTOUR("Contour", 2.0f, -0.02f, 0.25f),
    HIGH_KEY("High-Key", 3.2f, 0.02f, 0.60f),
}

data class PortraitLightingState(
    val virtualAperture: Float = 2.8f,
    val frontFillEnabled: Boolean = false,
    val frontFillStrength: Float = 0.5f,
    val preset: PortraitLightingPreset = PortraitLightingPreset.NATURAL,
)
