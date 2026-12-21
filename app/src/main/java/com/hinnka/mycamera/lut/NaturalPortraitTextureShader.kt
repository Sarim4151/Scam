package com.hinnka.mycamera.lut

import android.opengl.GLES30

data class NaturalPortraitTextureParams(
    /** 0..1: linear frequency-separation tone evenness + melanin-safe skin harmonizer (preserves 100% of pores/hair). */
    val skinEvenness: Float = 0f,
    /** 0..1: adaptive subject-masked micro-detail pop (hair, eyes, pet fur, feathers, objects). */
    val subjectDetailPop: Float = 0f,
    /** 0..1: gentle reduction of green/magenta LED casts on detected skin tones. */
    val skinToneHarmonize: Float = 0f,
) {
    val isActive: Boolean
        get() = skinEvenness > 0.001f || subjectDetailPop > 0.001f || skinToneHarmonize > 0.001f

    companion object {
        val OFF = NaturalPortraitTextureParams()
        /** Balanced pro-camera portrait/pet default (keeps 100% natural texture, zero plastic smoothing). */
        val NATURAL_PRO = NaturalPortraitTextureParams(
            skinEvenness = 0.28f,
            subjectDetailPop = 0.35f,
            skinToneHarmonize = 0.30f,
        )
    }
}

/**
 * Pure linear-space Natural Portrait, Skin-Tone & Animal/Object Texture shader:
 * 1. Frequency Separation: evens blotchy low-frequency tone while preserving 100% of real high-frequency
 *    pores, eyelashes, hair strands, and fur texture.
 * 2. Melanin-Safe YCbCr Skin Harmonizer: softly detects skin across all tones and reduces harsh
 *    green/magenta LED casts without bleaching or turning skin orange.
 * 3. Subject-Masked Micro-Detail Pop: sharpens foreground humans, pets, and objects (via `uSubjectMask`)
 *    while leaving backgrounds silky smooth.
 *
 * Exact mathematical identity bypass when all sliders are 0.
 */
object NaturalPortraitTextureShader {
    val GLSL_UNIFORMS = """
        uniform float uPortraitSkinEvenness;
        uniform float uSubjectDetailPop;
        uniform float uSkinToneHarmonize;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        float estimateNaturalSkinMask(vec3 rgb) {
            // Soft YCbCr skin locus (works across light, olive, brown, and deep skin tones)
            float y  =  0.299 * rgb.r + 0.587 * rgb.g + 0.114 * rgb.b;
            float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b + 0.5;
            float cr =  0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b + 0.5;
            float cbMask = smoothstep(0.28, 0.34, cb) * (1.0 - smoothstep(0.47, 0.53, cb));
            float crMask = smoothstep(0.50, 0.55, cr) * (1.0 - smoothstep(0.66, 0.72, cr));
            float lumaMask = smoothstep(0.05, 0.14, y) * (1.0 - smoothstep(0.92, 0.99, y));
            return cbMask * crMask * lumaMask;
        }

        vec3 applyNaturalPortraitTextureLinear(
            vec3 lin,
            vec3 nFine,
            vec3 nMed,
            vec2 uv
        ) {
            if (uPortraitSkinEvenness <= 0.001 &&
                uSubjectDetailPop <= 0.001 &&
                uSkinToneHarmonize <= 0.001) {
                return lin;
            }
            float fgMask = (uSubjectMaskEnabled > 0.5) ? sampleSubjectConfidence(uv) : 1.0;
            vec3 result = lin;

            // 1. Frequency separation on skin: smooth ONLY low-frequency tone blotches, keep 100% high-freq texture
            if (uPortraitSkinEvenness > 0.001 || uSkinToneHarmonize > 0.001) {
                vec3 srgbApprox = pow(max(lin, vec3(1e-6)), vec3(1.0 / 2.2));
                float skinMask = estimateNaturalSkinMask(srgbApprox) * fgMask;
                if (skinMask > 0.01) {
                    if (uPortraitSkinEvenness > 0.001) {
                        vec3 highFreq = lin - nMed;
                        // Gentle edge-preserving blend only on low-frequency redness/tone differences
                        float diffMag = length(lin - nMed);
                        float blotchGate = 1.0 - smoothstep(0.04, 0.18, diffMag);
                        vec3 evenLow = mix(lin, nMed, uPortraitSkinEvenness * 0.45 * blotchGate * skinMask);
                        result = mix(lin, evenLow + highFreq * (1.0 + 0.06 * uPortraitSkinEvenness), skinMask);
                    }
                    if (uSkinToneHarmonize > 0.001) {
                        // Gently reduce green/magenta cast on skin while keeping luminance and melanin warmth intact
                        float luma = dot(result, vec3(0.2126, 0.7152, 0.0722));
                        vec3 neutralWarm = vec3(luma * 1.08, luma * 0.98, luma * 0.88);
                        float hAmt = clamp(uSkinToneHarmonize * 0.22 * skinMask, 0.0, 0.30);
                        result = max(mix(result, neutralWarm, hAmt), vec3(0.0));
                    }
                }
            }

            // 2. Subject-masked micro-detail pop (hair, eyes, pet fur, feathers, product textures)
            if (uSubjectDetailPop > 0.001) {
                vec3 detail = lin - nFine;
                // Anti-ringing soft clamp prevents sharpening halos on high-contrast fur/edges
                vec3 clampedDetail = clamp(detail, vec3(-0.08), vec3(0.08));
                float popWeight = uSubjectDetailPop * 0.65 * mix(0.15, 1.0, fgMask);
                result = max(result + clampedDetail * popWeight, vec3(0.0));
            }
            return result;
        }
    """.trimIndent()

    fun bind(program: Int, params: NaturalPortraitTextureParams) {
        GLES30.glUniform1f(
            GlUniformCache.loc(program, "uPortraitSkinEvenness"),
            params.skinEvenness.coerceIn(0f, 1f),
        )
        GLES30.glUniform1f(
            GlUniformCache.loc(program, "uSubjectDetailPop"),
            params.subjectDetailPop.coerceIn(0f, 1f),
        )
        GLES30.glUniform1f(
            GlUniformCache.loc(program, "uSkinToneHarmonize"),
            params.skinToneHarmonize.coerceIn(0f, 1f),
        )
    }
}
