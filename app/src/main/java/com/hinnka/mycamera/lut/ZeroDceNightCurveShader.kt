package com.hinnka.mycamera.lut

import android.opengl.GLES30

/**
 * Zero-DCE (Zero-Reference Deep Curve Estimation) analytical 8-iteration pixel curve shader
 * for real-time low-light brightening without amplifying shadow noise or clipping highlights:
 * `x_{n+1} = x_n + A * x_n * (1 - x_n)`.
 */
object ZeroDceNightCurveShader {
    val GLSL_UNIFORMS = """
        uniform float uZeroDceEnabled;
        uniform float uZeroDceStrength;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyZeroDceNightCurve(vec3 linearRgb) {
            if (uZeroDceEnabled < 0.5 || uZeroDceStrength <= 0.001) return linearRgb;
            vec3 x = clamp(linearRgb, 0.0, 1.0);
            float y = dot(x, vec3(0.2126, 0.7152, 0.0722));
            // Adaptive curve parameter A: anchor true blacks so shadows never turn milky grey,
            // Adaptive curve applied to scalar luminance so deep blacks stay anchored and hues never skew
            float blackAnchor = smoothstep(0.008, 0.08, y);
            float highlightGuard = 1.0 - smoothstep(0.15, 0.75, y);
            float a = clamp(uZeroDceStrength, 0.0, 1.0) * blackAnchor * highlightGuard * 0.12;
            float yOut = y;
            for (int i = 0; i < 8; i++) {
                yOut = yOut + a * yOut * (1.0 - yOut);
            }
            float gain = max(yOut, y) / max(y, 1e-5);
            return max(linearRgb * gain, vec3(0.0));
        }
    """.trimIndent()

    fun bind(program: Int, enabled: Boolean, strength: Float = 0.65f) {
        GLES30.glUniform1f(GlUniformCache.loc(program, "uZeroDceEnabled"), if (enabled) 1f else 0f)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uZeroDceStrength"), strength.coerceIn(0f, 1f))
    }
}
