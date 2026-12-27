package com.hinnka.mycamera.model

/**
 * In-camera multiple exposure blend modes and perspective/tilt-shift controls.
 */
enum class MultipleExposureBlend(val displayName: String) {
    ADD("Additive"),
    AVERAGE("Average"),
    SCREEN("Screen"),
    LIGHTEN("Brighten (Lighten)"),
    DARKEN("Darken"),
    OVERLAY("Overlay"),
    ;

    fun blendChannel(base: Float, over: Float, weight: Float = 0.5f): Float {
        val b = base.coerceIn(0f, 1f)
        val o = over.coerceIn(0f, 1f)
        val w = weight.coerceIn(0f, 1f)
        return when (this) {
            ADD -> (b + o * w).coerceIn(0f, 1f)
            AVERAGE -> b * (1f - w) + o * w
            SCREEN -> 1f - (1f - b) * (1f - o * w)
            LIGHTEN -> maxOf(b, o)
            DARKEN -> minOf(b, o)
            OVERLAY -> {
                val ov = if (b < 0.5f) 2f * b * o else 1f - 2f * (1f - b) * (1f - o)
                b * (1f - w) + ov * w
            }
        }
    }

    companion object {
        fun fromPersistedName(name: String?): MultipleExposureBlend =
            entries.firstOrNull { it.name == name } ?: SCREEN
    }
}

enum class MultipleExposureShutter(val displayName: String, val frameCount: Int) {
    MANUAL_2("2 Exposures", 2),
    MANUAL_3("3 Exposures", 3),
    MANUAL_5("5 Exposures", 5),
    MANUAL_9("9 Exposures", 9),
    ;

    companion object {
        fun fromPersistedName(name: String?): MultipleExposureShutter =
            entries.firstOrNull { it.name == name } ?: MANUAL_2
    }
}

data class PerspectiveShift(
    val vertical: Float = 0f,
    val horizontal: Float = 0f,
    val rotationDeg: Float = 0f,
    val autoCrop: Boolean = true,
) {
    val isActive: Boolean
        get() = vertical != 0f || horizontal != 0f || rotationDeg != 0f

    companion object {
        val NONE = PerspectiveShift()
    }
}
