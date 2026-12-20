package com.hinnka.mycamera.lut

import android.opengl.GLES30

data class LensOpticalConfig(
    val enabled: Boolean = false,
    val distK1: Float = 0.0f,     // -0.25..+0.25 (barrel / pincushion)
    val distK2: Float = 0.0f,
    val tcaRed: Float = 1.0f,     // 0.992..1.008 (lateral CA R scale)
    val tcaBlue: Float = 1.0f,    // 0.992..1.008 (lateral CA B scale)
    val vignetteK1: Float = 0.0f, // 0..0.45 corner illumination recovery
)

/**
 * Optical Lens Correction shader inspired by Lensfun & Lens-Correction-GLSL:
 * applies radial distortion, lateral chromatic aberration (per-channel R/G/B scaling),
 * and corner vignette recovery in linear/preview UV space.
 */
object LensOpticalCorrectionShader {
    val GLSL_UNIFORMS = """
        uniform float uLensCorrEnabled;
        uniform float uLensDistK1;
        uniform float uLensDistK2;
        uniform float uLensTcaRed;
        uniform float uLensTcaBlue;
        uniform float uLensVigK1;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec2 lensCorrectedUv(vec2 uv, float channelScale) {
            if (uLensCorrEnabled < 0.5) return uv;
            vec2 p = uv - vec2(0.5);
            float r2 = dot(p, p);
            float radial = 1.0 + uLensDistK1 * r2 + uLensDistK2 * r2 * r2;
            return clamp(p * radial * channelScale + vec2(0.5), vec2(0.0), vec2(1.0));
        }

        float lensVignetteGain(vec2 uv) {
            if (uLensCorrEnabled < 0.5 || abs(uLensVigK1) < 0.001) return 1.0;
            vec2 p = uv - vec2(0.5);
            float r2 = dot(p, p);
            return clamp(1.0 + uLensVigK1 * r2, 0.5, 2.2);
        }
    """.trimIndent()

    fun bind(program: Int, c: LensOpticalConfig) {
        GLES30.glUniform1f(GlUniformCache.loc(program, "uLensCorrEnabled"), if (c.enabled) 1f else 0f)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uLensDistK1"), c.distK1.coerceIn(-0.3f, 0.3f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uLensDistK2"), c.distK2.coerceIn(-0.3f, 0.3f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uLensTcaRed"), c.tcaRed.coerceIn(0.985f, 1.015f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uLensTcaBlue"), c.tcaBlue.coerceIn(0.985f, 1.015f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uLensVigK1"), c.vignetteK1.coerceIn(-0.3f, 0.6f))
    }
}
