package com.hinnka.mycamera.camera

/**
 * 11+ Scene Presets and lightweight offline Scene Advisor, fully compatible with all
 * 19 RAW rendering engines.
 */
enum class ScenePreset(
    val label: String,
    val evBias: Float,
    val contrast: Float,
    val warmth: Float,
    val saturation: Float,
    val monochrome: Boolean = false,
) {
    NONE("Enhanced Auto", 0.0f, 0.0f, 0.0f, 0.0f),
    ACTION("Action", 0.0f, 0.08f, 0.0f, 0.05f),
    BRIGHT_SNOW("Bright Snow", 0.7f, 0.05f, -0.05f, 0.0f),
    ENVIRONMENTAL_PORTRAIT("Environmental Portrait", 0.15f, -0.04f, 0.06f, 0.04f),
    FESTIVAL_LIGHTS("Festival Lights", -0.3f, 0.12f, 0.04f, 0.14f),
    GOLDEN_HOUR("Golden-Hour", 0.1f, 0.04f, 0.18f, 0.10f),
    MONOCHROME_PORTRAIT("Monochrome Portrait", 0.0f, 0.14f, 0.0f, -1.0f, monochrome = true),
    NATURAL_COLOR("Natural Color", 0.0f, 0.0f, 0.0f, 0.0f),
    NIGHT_SHOT("Night Shot", -0.2f, 0.06f, -0.02f, 0.04f),
    STAGE("Stage", -0.4f, 0.10f, 0.0f, 0.06f),
    STREET("Street", -0.1f, 0.10f, 0.02f, -0.04f),
    STUDIO_PORTRAIT("Studio Portrait", 0.1f, 0.04f, 0.04f, 0.02f),
    WINDOW_LIGHT("Window-Light", 0.15f, -0.02f, 0.05f, 0.0f),
}

enum class SceneAdvisorHint(
    val label: String,
    val guidance: String,
) {
    BALANCED("Balanced", "Exposure is well balanced across highlights and shadows."),
    BACKLIT("Backlit", "Subject is darker than background; try +0.5 EV or fill light."),
    HIGHLIGHTS("Highlights", "Bright highlights detected; dial -0.3 to -0.7 EV to protect detail."),
    LOW_LIGHT("Low light", "Low ambient light; hold steady or enable Night / Burst Super-Res."),
    ;

    companion object {
        fun evaluateOfflineHint(
            avgLuma: Float,
            highlightRatio: Float,
            shadowRatio: Float,
        ): SceneAdvisorHint = when {
            highlightRatio > 0.22f && shadowRatio > 0.25f -> BACKLIT
            highlightRatio > 0.28f -> HIGHLIGHTS
            avgLuma < 0.16f -> LOW_LIGHT
            else -> BALANCED
        }
    }
}
