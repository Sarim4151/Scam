package com.hinnka.mycamera.model

/**
 * Curated studio lighting presets and background styles inspired by PhotonCamera custom builds.
 */
data class StudioRgb(val r: Float, val g: Float, val b: Float)

enum class StudioBackgroundStyle(val displayName: String) {
    NATURAL("Natural"),
    GRADIENT_DARK("Dark Gradient"),
    SEAMLESS_WHITE("Seamless White"),
    SEAMLESS_GREY("Neutral Grey"),
    COLOR_GEL("Color Gel"),
}

data class StudioLight(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float = 0.7f,
    val intensity: Float = 1.0f,
    val softness: Float = 0.55f,
    val color: StudioRgb = StudioRgb(1f, 0.98f, 0.95f),
)

data class StudioLightingPreset(
    val id: String,
    val displayName: String,
    val description: String,
    val lights: List<StudioLight>,
    val backgroundStyle: StudioBackgroundStyle = StudioBackgroundStyle.NATURAL,
    val ambientStrength: Float = 0.25f,
    val backgroundDim: Float = 0.15f,
) {
    companion object {
        val ALL = listOf(
            StudioLightingPreset(
                id = "rembrandt",
                displayName = "Rembrandt",
                description = "45° key light with soft cheek shadow triangle",
                lights = listOf(
                    StudioLight("key", x = 0.68f, y = 0.30f, z = 0.75f, intensity = 1.25f, softness = 0.50f, color = StudioRgb(1f, 0.95f, 0.88f)),
                    StudioLight("fill", x = 0.22f, y = 0.45f, z = 0.90f, intensity = 0.32f, softness = 0.85f, color = StudioRgb(0.86f, 0.91f, 1f)),
                ),
                backgroundStyle = StudioBackgroundStyle.GRADIENT_DARK,
                ambientStrength = 0.18f,
                backgroundDim = 0.35f,
            ),
            StudioLightingPreset(
                id = "butterfly",
                displayName = "Butterfly",
                description = "Centered high beauty light for symmetrical sculpting",
                lights = listOf(
                    StudioLight("key", x = 0.50f, y = 0.18f, z = 0.82f, intensity = 1.15f, softness = 0.62f),
                    StudioLight("bounce", x = 0.50f, y = 0.86f, z = 0.75f, intensity = 0.38f, softness = 0.90f),
                ),
                ambientStrength = 0.28f,
                backgroundDim = 0.18f,
            ),
            StudioLightingPreset(
                id = "split",
                displayName = "Split",
                description = "Dramatic 90° side light splitting the subject in half",
                lights = listOf(
                    StudioLight("key", x = 0.92f, y = 0.45f, z = 0.50f, intensity = 1.40f, softness = 0.32f),
                ),
                backgroundStyle = StudioBackgroundStyle.GRADIENT_DARK,
                ambientStrength = 0.08f,
                backgroundDim = 0.55f,
            ),
            StudioLightingPreset(
                id = "rim_glow",
                displayName = "Rim Glow",
                description = "Warm edge backlight with gentle front fill",
                lights = listOf(
                    StudioLight("rim_l", x = 0.14f, y = 0.28f, z = -0.35f, intensity = 1.35f, softness = 0.45f, color = StudioRgb(1f, 0.88f, 0.72f)),
                    StudioLight("rim_r", x = 0.86f, y = 0.28f, z = -0.35f, intensity = 1.15f, softness = 0.45f, color = StudioRgb(0.78f, 0.88f, 1f)),
                    StudioLight("fill", x = 0.50f, y = 0.48f, z = 0.95f, intensity = 0.42f, softness = 0.90f),
                ),
                ambientStrength = 0.16f,
                backgroundDim = 0.42f,
            ),
            StudioLightingPreset(
                id = "high_key",
                displayName = "High Key",
                description = "Bright, clean editorial wrap with minimal shadows",
                lights = listOf(
                    StudioLight("key_l", x = 0.28f, y = 0.35f, z = 0.90f, intensity = 1.05f, softness = 0.90f),
                    StudioLight("key_r", x = 0.72f, y = 0.35f, z = 0.90f, intensity = 1.05f, softness = 0.90f),
                ),
                backgroundStyle = StudioBackgroundStyle.SEAMLESS_WHITE,
                ambientStrength = 0.55f,
                backgroundDim = 0.0f,
            ),
            StudioLightingPreset(
                id = "low_key",
                displayName = "Low Key",
                description = "Moody spotlight with deep falloff into darkness",
                lights = listOf(
                    StudioLight("spot", x = 0.58f, y = 0.24f, z = 0.65f, intensity = 1.35f, softness = 0.28f, color = StudioRgb(1f, 0.96f, 0.90f)),
                ),
                backgroundStyle = StudioBackgroundStyle.GRADIENT_DARK,
                ambientStrength = 0.06f,
                backgroundDim = 0.70f,
            ),
            StudioLightingPreset(
                id = "neon_duo",
                displayName = "Neon Duo",
                description = "Cyberpunk cyan & magenta dual cross-lights",
                lights = listOf(
                    StudioLight("cyan", x = 0.15f, y = 0.38f, z = 0.60f, intensity = 1.30f, softness = 0.55f, color = StudioRgb(0.20f, 0.90f, 1.0f)),
                    StudioLight("magenta", x = 0.85f, y = 0.42f, z = 0.60f, intensity = 1.25f, softness = 0.55f, color = StudioRgb(1.0f, 0.28f, 0.72f)),
                ),
                backgroundStyle = StudioBackgroundStyle.COLOR_GEL,
                ambientStrength = 0.10f,
                backgroundDim = 0.50f,
            ),
        )

        fun byId(id: String?): StudioLightingPreset? = ALL.firstOrNull { it.id == id }
    }
}
