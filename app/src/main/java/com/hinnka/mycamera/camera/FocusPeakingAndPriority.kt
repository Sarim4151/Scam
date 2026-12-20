package com.hinnka.mycamera.camera

import android.opengl.GLES30
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

enum class ProExposurePriority(val label: String) {
    MANUAL("M"),
    SHUTTER("Tv"),
    ISO("ISO-P"),
    ;

    fun next(): ProExposurePriority {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

object ExposurePrioritySolver {
    /**
     * Auto-solves the paired exposure parameter from the metered exposure product (`iso * shutterNs`):
     * - `SHUTTER (Tv)`: locks [shutterNs] and solves `ISO`
     * - `ISO (ISO-P)`: locks [iso] and solves `shutterNs`
     */
    fun solve(
        mode: ProExposurePriority,
        meteredIso: Int,
        meteredShutterNs: Long,
        selectedIso: Int,
        selectedShutterNs: Long,
        minIso: Int = 50,
        maxIso: Int = 12800,
        minShutterNs: Long = 100_000L,
        maxShutterNs: Long = 8_000_000_000L,
    ): Pair<Int, Long> {
        val evProduct = meteredIso.coerceAtLeast(1).toDouble() * meteredShutterNs.coerceAtLeast(1L).toDouble()
        return when (mode) {
            ProExposurePriority.MANUAL -> selectedIso.coerceIn(minIso, maxIso) to
                selectedShutterNs.coerceIn(minShutterNs, maxShutterNs)
            ProExposurePriority.SHUTTER -> {
                val lockedShutter = selectedShutterNs.coerceIn(minShutterNs, maxShutterNs)
                val solvedIso = (evProduct / lockedShutter).roundToInt().coerceIn(minIso, maxIso)
                solvedIso to lockedShutter
            }
            ProExposurePriority.ISO -> {
                val lockedIso = selectedIso.coerceIn(minIso, maxIso)
                val solvedShutter = (evProduct / lockedIso).toLong().coerceIn(minShutterNs, maxShutterNs)
                lockedIso to solvedShutter
            }
        }
    }

    /**
     * Computes approximate hyperfocal distance in meters: H = f^2 / (N * c) + f.
     * Uses typical smartphone/compact circle of confusion (c = 0.019mm for equiv 35mm focal length).
     */
    fun computeHyperfocalMeters(
        equivFocalMm: Float,
        apertureF: Float,
        cocMm: Float = 0.019f,
    ): Float {
        if (equivFocalMm <= 0f || apertureF <= 0f || cocMm <= 0f) return 0f
        val hMm = (equivFocalMm * equivFocalMm) / (apertureF * cocMm) + equivFocalMm
        return hMm / 1000f
    }
}

/**
 * Preview-only GLSL Sobel edge-detection Focus Peaking overlay tinted with the active
 * RangefinderTheme accent color. Never alters saved/recorded image pixels.
 */
object FocusPeakingShader {
    val GLSL_UNIFORMS = """
        uniform float uFocusPeakingEnabled;
        uniform vec3 uFocusPeakingColor;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyFocusPeakingOverlay(
            vec3 displayRgb,
            vec4 edgeLuma
        ) {
            if (uFocusPeakingEnabled < 0.5) return displayRgb;
            float gx = edgeLuma.y - edgeLuma.x;
            float gy = edgeLuma.w - edgeLuma.z;
            float edge = sqrt(gx * gx + gy * gy);
            float mask = smoothstep(0.08, 0.24, edge);
            return mix(displayRgb, uFocusPeakingColor, mask * 0.85);
        }
    """.trimIndent()

    fun bind(program: Int, enabled: Boolean, color: Color) {
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uFocusPeakingEnabled"), if (enabled) 1f else 0f)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(program, "uFocusPeakingColor"), color.red, color.green, color.blue)
    }
}
