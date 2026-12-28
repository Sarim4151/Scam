package com.hinnka.mycamera.lut

import android.opengl.GLES30

/**
 * Perceptual Color Balance RGB adapted from darktable UCS / emulsion colorbalance.glsl reference.
 * Runs in linear working space with independent shadow/midtone/highlight tinting,
 * perceptual saturation, and brilliance (zero neon clipping or skin skew).
 */
data class ColorBalanceRgbParams(
    val enabled: Boolean = false,
    val saturation: Float = 0f,     // -1..+1
    val brilliance: Float = 0f,     // -1..+1
    val shadowTintR: Float = 0f,
    val shadowTintG: Float = 0f,
    val shadowTintB: Float = 0f,
    val midtoneTintR: Float = 0f,
    val midtoneTintG: Float = 0f,
    val midtoneTintB: Float = 0f,
    val highlightTintR: Float = 0f,
    val highlightTintG: Float = 0f,
    val highlightTintB: Float = 0f,
)

object ColorBalanceRgbShader {
    val GLSL_UNIFORMS = """
        uniform float uCbEnabled;
        uniform float uCbSaturation;
        uniform float uCbBrilliance;
        uniform vec3 uCbShadowTint;
        uniform vec3 uCbMidtoneTint;
        uniform vec3 uCbHighlightTint;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyColorBalanceRgbLinear(vec3 linearRgb) {
            if (uCbEnabled < 0.5) return linearRgb;
            vec3 rgb = max(linearRgb, vec3(0.0));
            float y = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 1e-5);

            // Smooth 3-way luminance masks (shadows / midtones / highlights)
            float wShadow = pow(max(clamp(1.0 - y / (y + 0.18), 0.0, 1.0), 1e-6), 1.6);
            float wHighlight = pow(max(clamp(y / (y + 0.45), 0.0, 1.0), 1e-6), 1.6);
            float wMidtone = clamp(1.0 - wShadow - wHighlight, 0.0, 1.0);

            vec3 tintOffset = uCbShadowTint * wShadow + uCbMidtoneTint * wMidtone + uCbHighlightTint * wHighlight;
            rgb = max(rgb + tintOffset * y * 0.45, vec3(0.0));

            // Perceptual brilliance & saturation (protects extreme highlights and skin locus)
            float yNew = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 1e-5);
            float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
            float skinMask = smoothstep(0.0, 0.04, rgb.r - rgb.b) *
                (1.0 - smoothstep(0.08, 0.25, abs((rgb.r - rgb.g) - (rgb.g - rgb.b))));
            float satGain = 1.0 + uCbSaturation * (0.45 * (1.0 - 0.5 * skinMask));
            float brillGain = 1.0 + uCbBrilliance * smoothstep(0.02, 0.45, chroma) * 0.28 * (1.0 - 0.5 * skinMask);
            rgb = max(mix(vec3(yNew), rgb, satGain), vec3(0.0)) * brillGain;
            return max(rgb, vec3(0.0));
        }
    """.trimIndent()

    fun bind(program: Int, p: ColorBalanceRgbParams) {
        GLES30.glUniform1f(GlUniformCache.loc(program, "uCbEnabled"), if (p.enabled) 1f else 0f)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uCbSaturation"), p.saturation.coerceIn(-1f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uCbBrilliance"), p.brilliance.coerceIn(-1f, 1f))
        GLES30.glUniform3f(GlUniformCache.loc(program, "uCbShadowTint"), p.shadowTintR, p.shadowTintG, p.shadowTintB)
        GLES30.glUniform3f(GlUniformCache.loc(program, "uCbMidtoneTint"), p.midtoneTintR, p.midtoneTintG, p.midtoneTintB)
        GLES30.glUniform3f(GlUniformCache.loc(program, "uCbHighlightTint"), p.highlightTintR, p.highlightTintG, p.highlightTintB)
    }
}
