package com.hinnka.mycamera.lut

import android.opengl.GLES30

enum class ProMistStrength(val label: String, val amount: Float) {
    OFF("Off", 0.0f),
    ONE_EIGHTH("1/8", 0.16f),
    ONE_QUARTER("1/4", 0.30f),
    ONE_HALF("1/2", 0.48f),
    ;

    fun next(): ProMistStrength {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class OpticalFilterParams(
    val proMist: ProMistStrength = ProMistStrength.OFF,
    val anamorphicStreakEnabled: Boolean = false,
    val streakStrength: Float = 0.25f,
)

/**
 * Optical Diffusion (Black Pro-Mist Off / 1/8 / 1/4 / 1/2) & subtle Anamorphic horizontal
 * streak flare in linear working space before tone mapping.
 */
object OpticalFilterShader {
    val GLSL_UNIFORMS = """
        uniform float uProMistAmount;
        uniform float uAnamorphicStreak;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyOpticalFiltersLinear(vec3 linearRgb, vec3 blurHighlightRgb, vec3 horizStreakRgb) {
            vec3 outRgb = max(linearRgb, vec3(0.0));
            if (uProMistAmount > 0.001) {
                float bY = dot(blurHighlightRgb, vec3(0.2126, 0.7152, 0.0722));
                float bloom = smoothstep(0.45, 1.4, bY);
                outRgb = mix(outRgb, outRgb + blurHighlightRgb * bloom * 0.55, uProMistAmount);
                // Soften micro-black floor slightly like authentic Black Pro-Mist
                outRgb += vec3(0.008 * uProMistAmount);
            }
            if (uAnamorphicStreak > 0.001) {
                float sY = dot(horizStreakRgb, vec3(0.2126, 0.7152, 0.0722));
                float flare = smoothstep(0.75, 1.8, sY);
                outRgb += vec3(0.18, 0.42, 0.95) * flare * uAnamorphicStreak * 0.45;
            }
            return max(outRgb, vec3(0.0));
        }
    """.trimIndent()

    fun bind(program: Int, p: OpticalFilterParams) {
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uProMistAmount"), p.proMist.amount)
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(program, "uAnamorphicStreak"),
            if (p.anamorphicStreakEnabled) p.streakStrength.coerceIn(0f, 1f) else 0f,
        )
    }
}
