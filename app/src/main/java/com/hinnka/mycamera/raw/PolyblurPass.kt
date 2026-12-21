package com.hinnka.mycamera.raw

import android.opengl.GLES30
import com.hinnka.mycamera.lut.GlUniformCache

enum class PolyblurMode(val id: Int, val label: String) {
    OFF(0, "Off"),
    SUBTLE(1, "Subtle"),
    AUTO(2, "Auto"),
    ;

    fun next(): PolyblurMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Lightweight GLSL polynomial-reblurring deconvolution pass (Polyblur) with strict
 * anti-ringing neighborhood clamping—removes mild lens softness and micro-motion blur
 * without aggressive unsharp-mask halos.
 */
internal object PolyblurPass {
    val GLSL_UNIFORMS = """
        uniform int uPolyblurMode;
        uniform float uPolyblurStrength;
        uniform vec2 uPolyblurMotionVec;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyPolyblurAntiRing(
            sampler2D tex,
            vec2 uv,
            vec2 texelSize,
            vec3 centerRgb
        ) {
            if (uPolyblurMode == 0 || uPolyblurStrength <= 0.001) return centerRgb;

            // 1st-order Gaussian / directional gyro-PSF blur G*I
            vec2 dirOff = length(uPolyblurMotionVec) > 0.05 ? uPolyblurMotionVec * texelSize : vec2(0.0);
            vec3 n = texture(tex, uv + vec2(0.0, -texelSize.y) + dirOff).rgb;
            vec3 s = texture(tex, uv + vec2(0.0,  texelSize.y) - dirOff).rgb;
            vec3 e = texture(tex, uv + vec2( texelSize.x, 0.0) + dirOff).rgb;
            vec3 w = texture(tex, uv + vec2(-texelSize.x, 0.0) - dirOff).rgb;
            vec3 g1 = (centerRgb * 4.0 + (n + s + e + w) * 2.0) / 12.0;

            // 2nd-order wider blur G*(G*I) for polynomial series:
            // I_deblur = I + alpha*(I - G1) + beta*(I - G2)
            vec3 ne = texture(tex, uv + vec2( texelSize.x, -texelSize.y)).rgb;
            vec3 nw = texture(tex, uv + vec2(-texelSize.x, -texelSize.y)).rgb;
            vec3 se = texture(tex, uv + vec2( texelSize.x,  texelSize.y)).rgb;
            vec3 sw = texture(tex, uv + vec2(-texelSize.x,  texelSize.y)).rgb;
            vec3 g2 = (g1 * 4.0 + (ne + nw + se + sw)) / 8.0;

            float alpha = (uPolyblurMode == 1) ? 0.35 * uPolyblurStrength : 0.65 * uPolyblurStrength;
            float beta  = (uPolyblurMode == 1) ? 0.12 * uPolyblurStrength : 0.25 * uPolyblurStrength;
            vec3 deblurred = centerRgb + alpha * (centerRgb - g1) + beta * (centerRgb - g2);

            // Anti-ringing clamp strictly within local min/max envelope
            vec3 localMin = min(centerRgb, min(min(n, s), min(e, w)));
            vec3 localMax = max(centerRgb, max(max(n, s), max(e, w)));
            return clamp(deblurred, localMin, localMax);
        }
    """.trimIndent()

    fun bind(
        program: Int,
        mode: PolyblurMode,
        strength: Float = 1.0f,
        motionVecX: Float = 0f,
        motionVecY: Float = 0f,
    ) {
        GLES30.glUniform1i(GlUniformCache.loc(program, "uPolyblurMode"), mode.id)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uPolyblurStrength"), strength.coerceIn(0f, 1.5f))
        GLES30.glUniform2f(GlUniformCache.loc(program, "uPolyblurMotionVec"), motionVecX, motionVecY)
    }
}
