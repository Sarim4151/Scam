package com.hinnka.mycamera.preview

/**
 * Focus peaking visual styles and color presets for manual focus assistance.
 */
enum class FocusPeakingStyle(
    val displayName: String,
    val edgeThreshold: Float,
    val thicknessPx: Float,
) {
    OFF("Off", 1f, 0f),
    CLASSIC_FINE("Fine Edge", 0.22f, 1.0f),
    HIGH_CONTRAST("High Contrast", 0.14f, 1.5f),
    BOLD("Bold", 0.10f, 2.0f),
    ;

    val isEnabled: Boolean get() = this != OFF

    companion object {
        fun fromPersistedName(name: String?): FocusPeakingStyle =
            entries.firstOrNull { it.name == name } ?: OFF
    }
}

enum class FocusPeakingColor(val displayName: String, val argb: Int) {
    RED("Red", 0xFFFF3B30.toInt()),
    GREEN("Green", 0xFF34C759.toInt()),
    YELLOW("Yellow", 0xFFFFD60A.toInt()),
    CYAN("Cyan", 0xFF32ADE6.toInt()),
    WHITE("White", 0xFFFFFFFF.toInt()),
    ;

    companion object {
        fun fromPersistedName(name: String?): FocusPeakingColor =
            entries.firstOrNull { it.name == name } ?: RED
    }
}
