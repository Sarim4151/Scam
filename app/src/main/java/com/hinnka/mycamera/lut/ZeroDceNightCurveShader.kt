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
            // Adaptive curve parameter A: stronger lift in deep shadows, rolls off to 0 in highlights
            float a = clamp(uZeroDceStrength, 0.0, 1.0) * (1.0 - smoothstep(0.15, 0.75, y)) * 0.42;
            for (int i = 0; i < 8; i++) {
                x = x + a * x * (vec3(1.0) - x);
            }
            return max(x, linearRgb);
        }
    """.trimIndent()

    fun bind(program: Int, enabled: Boolean, strength: Float = 0.65f) {
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uZeroDceEnabled"), if (enabled) 1f else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uZeroDceStrength"), strength.coerceIn(0f, 1f))
    }
}
