package com.hinnka.mycamera.raw

import android.opengl.GLES30

/**
 * Mixed-illuminant Neural White Balance & Color Constancy helper (inspired by Deep_White_Balance):
 * neutralizes harsh indoor sodium-vapor / fluorescent casts in midtones while protecting
 * warm golden-hour highlights and human skin tones.
 */
object NeuralWhiteBalanceCorrector {
    val GLSL_UNIFORMS = """
        uniform float uNeuralWbEnabled;
        uniform float uNeuralWbStrength;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyNeuralWhiteBalanceLinear(vec3 linearRgb) {
            if (uNeuralWbEnabled < 0.5 || uNeuralWbStrength <= 0.001) return linearRgb;
            vec3 rgb = max(linearRgb, vec3(0.0));
            float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            if (y < 0.015) return rgb;

            // Gray-world / von Kries adaptation weighted toward neutral midtones
            float avgCh = (rgb.r + rgb.g + rgb.b) / 3.0;
            vec3 gains = clamp(vec3(avgCh) / max(rgb, vec3(1e-4)), vec3(0.82), vec3(1.22));
            vec3 balanced = rgb * gains;

            // Protect skin locus & bright golden highlights
            float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
            float skinMask = smoothstep(0.0, 0.08, rgb.r - rgb.b) *
                (1.0 - smoothstep(0.08, 0.25, abs((rgb.r - rgb.g) - (rgb.g - rgb.b))));
            float w = clamp(uNeuralWbStrength, 0.0, 1.0) * 0.35 * (1.0 - 0.65 * skinMask) * (1.0 - smoothstep(0.55, 0.95, y)) * (1.0 - smoothstep(0.15, 0.45, chroma));
            return mix(rgb, balanced, w);
        }
    """.trimIndent()

    fun bind(program: Int, enabled: Boolean, strength: Float = 0.65f) {
        GLES30.glUniform1f(com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uNeuralWbEnabled"), if (enabled) 1f else 0f)
        GLES30.glUniform1f(com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uNeuralWbStrength"), strength.coerceIn(0f, 1f))
    }
}
