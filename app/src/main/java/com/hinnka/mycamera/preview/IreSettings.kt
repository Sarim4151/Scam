package com.hinnka.mycamera.preview

/**
 * IRE false-color and zebra exposure monitor settings (0–100 IRE scale).
 */
data class IreSettings(
    val enabled: Boolean = false,
    val zebraHighlightIre: Float = 95f,
    val zebraShadowIre: Float = 5f,
    val falseColorEnabled: Boolean = false,
    val opacity: Float = 0.65f,
) {
    /**
     * Maps normalized linear/sRGB luma (0f..1f) to a cinema false-color ARGB indicator.
     */
    fun falseColorForLuma(luma: Float): Int {
        val ire = (luma.coerceIn(0f, 1f) * 100f)
        return when {
            ire < 2f -> 0xFF7B2CBF.toInt()    // Crushed black (purple)
            ire < 12f -> 0xFF1D4ED8.toInt()   // Deep shadow (blue)
            ire < 45f -> 0xFF06B6D4.toInt()   // Underexposed / cool shadow (cyan)
            ire < 55f -> 0xFF22C55E.toInt()   // Middle grey ~18% (green)
            ire < 72f -> 0xFFF472B6.toInt()   // Skin tone zone (pink)
            ire < 88f -> 0xFFFACC15.toInt()   // Bright highlight warning (yellow)
            ire < 97f -> 0xFFFB923C.toInt()   // Near clip (orange)
            else -> 0xFFEF4444.toInt()        // Clipped white (red)
        }
    }

    fun isHighlightClipped(luma: Float): Boolean =
        luma.coerceIn(0f, 1f) * 100f >= zebraHighlightIre.coerceIn(50f, 100f)

    fun isShadowCrushed(luma: Float): Boolean =
        luma.coerceIn(0f, 1f) * 100f <= zebraShadowIre.coerceIn(0f, 50f)

    companion object {
        val DEFAULT = IreSettings()
    }
}
