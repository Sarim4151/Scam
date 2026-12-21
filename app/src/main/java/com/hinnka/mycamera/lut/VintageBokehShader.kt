package com.hinnka.mycamera.lut

import android.opengl.GLES30

enum class OpticalBokehProfile(val id: Int, val label: String) {
    OFF(0, "Off"),
    SWIRLY_HELIOS(1, "Helios-44 Swirl"),
    CATS_EYE_NOCTILUX(2, "Noctilux Cat's-Eye"),
    BLADES_6(3, "6-Blade Hex"),
    BLADES_7(4, "7-Blade"),
    BLADES_9(5, "9-Blade"),
    SPHERICAL_GLOW(6, "Spherical Glow"),
    ;

    fun next(): OpticalBokehProfile {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Vintage Optical Bokeh shader parameter/GLSL definition combining foreground subject mask
 * + depth map with optical aperture shaping (reference: kuwacom/ray).
 */
object VintageBokehShader {
    val GLSL_UNIFORMS = """
        uniform int uVintageBokehProfile;
        uniform float uVintageBokehStrength;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        float opticalApertureShape(vec2 p, vec2 uv, int profile) {
            float r = length(p);
            float angle = (r > 1e-5) ? atan(p.y, p.x) : 0.0;
            if (profile == 1) {
                // Swirly Helios-44 tangential elongation toward frame corners
                vec2 d = uv - vec2(0.5);
                float tangAngle = atan(d.y, d.x) + 1.5707963;
                float stretch = 1.0 + length(d) * 1.15 * abs(cos(angle - tangAngle));
                return smoothstep(1.0, 0.72, r / stretch);
            }
            if (profile == 2) {
                // Cat's-Eye Noctilux mechanical vignetting ellipse in corners
                vec2 d = uv - vec2(0.5);
                float cornerClip = smoothstep(0.0, 0.45, length(d));
                float ellipse = length(vec2(p.x * (1.0 + cornerClip * 0.65), p.y));
                return smoothstep(1.0, 0.75, ellipse);
            }
            if (profile == 3 || profile == 4 || profile == 5) {
                float blades = (profile == 3) ? 6.0 : ((profile == 4) ? 7.0 : 9.0);
                float sector = 6.2831853 / blades;
                float poly = cos(floor(0.5 + angle / sector) * sector - angle) * r;
                return smoothstep(0.88, 0.68, poly);
            }
            if (profile == 6) {
                // Wide-open spherical glow: soft bright center + gentle halo
                return exp(-r * r * 2.1);
            }
            return smoothstep(1.0, 0.78, r);
        }
    """.trimIndent()

    fun bind(program: Int, profile: OpticalBokehProfile, strength: Float) {
        GLES30.glUniform1i(GlUniformCache.loc(program, "uVintageBokehProfile"), profile.id)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uVintageBokehStrength"), strength.coerceIn(0f, 1f))
    }
}
