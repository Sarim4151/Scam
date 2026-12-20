package com.hinnka.mycamera.lut

import android.opengl.GLES30

/**
 * Edge-avoiding 3-band (Fine / Medium / Coarse) wavelet local micro-contrast equalizer
 * inspired by darktable / emulsion eq.frag.glsl—adds optical clarity without sharpening halos.
 */
data class WaveletContrastParams(
    val fine: Float = 0f,    // -1..+1
    val medium: Float = 0f,  // -1..+1
    val coarse: Float = 0f,  // -1..+1
) {
    val isActive: Boolean get() = fine != 0f || medium != 0f || coarse != 0f
}

object WaveletMicroContrastShader {
    val GLSL_UNIFORMS = """
        uniform vec3 uWaveletBands; // x=fine, y=medium, z=coarse
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        vec3 applyWaveletMicroContrast(vec3 centerRgb, vec3 fineAvg, vec3 medAvg, vec3 coarseAvg) {
            if (dot(abs(uWaveletBands), vec3(1.0)) < 0.001) return centerRgb;
            vec3 dFine = centerRgb - fineAvg;
            vec3 dMed = fineAvg - medAvg;
            vec3 dCoarse = medAvg - coarseAvg;

            // Edge-avoiding soft clamping prevents bright sky halos
            dFine = clamp(dFine, vec3(-0.18), vec3(0.18));
            dMed = clamp(dMed, vec3(-0.22), vec3(0.22));
            dCoarse = clamp(dCoarse, vec3(-0.25), vec3(0.25));

            vec3 outRgb = centerRgb +
                dFine * uWaveletBands.x * 0.65 +
                dMed * uWaveletBands.y * 0.50 +
                dCoarse * uWaveletBands.z * 0.40;
            return max(outRgb, vec3(0.0));
        }
    """.trimIndent()

    fun bind(program: Int, p: WaveletContrastParams) {
        GLES30.glUniform3f(
            GLES30.glGetUniformLocation(program, "uWaveletBands"),
            p.fine.coerceIn(-1f, 1f),
            p.medium.coerceIn(-1f, 1f),
            p.coarse.coerceIn(-1f, 1f),
        )
    }
}
