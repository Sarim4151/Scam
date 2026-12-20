package com.hinnka.mycamera.raw

/**
 * Jed Smith's OpenDRT v1.1.0 scene-linear display transform in GLSL (Rec.2020 working space).
 * Provides hue-preserving highlight desaturation, smooth chromaticity rolloff, and a clean shadow toe.
 */
internal object OpenDrtToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
        """.trimIndent(),
        engineFunctions = """
            vec3 applyOpenDrt(vec3 rec2020) {
                vec3 rgb = max(rec2020, vec3(0.0));

                // 1. OpenDRT inset / purity compression in linear Rec.2020
                const mat3 openDrtInset = mat3(
                    0.78, 0.14, 0.08,
                    0.06, 0.84, 0.10,
                    0.04, 0.10, 0.86
                );
                vec3 insetRgb = max(rgb * openDrtInset, vec3(0.0));

                // 2. Perceptual weighted norm (OpenDRT v1.1.0 style luminance norm)
                float maxCh = max(insetRgb.r, max(insetRgb.g, insetRgb.b));
                float luma = dot(insetRgb, vec3(0.2627, 0.6780, 0.0593));
                float norm = mix(luma, maxCh, 0.42);
                norm = max(norm, 1e-6);

                // 3. Michaelis-Menten tone scale with smooth flare/shadow toe
                const float contrast = 1.18;
                const float flare = 0.012;
                const float lp = 1.05;
                float nPow = pow(norm, contrast);
                float ts = nPow / (nPow + lp * 0.62);
                float toe = (ts * ts) / (ts + flare);
                float tonedNorm = clamp(toe, 0.0, 1.0);

                // 4. Hue-preserving highlight desaturation / smooth chromaticity rolloff
                vec3 ratio = insetRgb / norm;
                float dechroma = smoothstep(0.32, 0.96, tonedNorm);
                vec3 desatRatio = mix(ratio, vec3(1.0), dechroma * 0.72);
                vec3 toned = desatRatio * tonedNorm;

                // 5. Inverse inset to restore midtone saturation cleanly
                const mat3 openDrtOutset = mat3(
                     1.32, -0.22, -0.10,
                    -0.08,  1.22, -0.14,
                    -0.04, -0.14,  1.18
                );
                vec3 outRec2020 = max(toned * openDrtOutset, vec3(0.0));

                // 6. Soft shoulder clamp in linear Rec.2020 before uOutputTransform
                return outRec2020 / (1.0 + 0.08 * outRec2020);
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyOpenDrt(color);
            }
        """.trimIndent(),
    )
}

internal class OpenDrtToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OpenDrtToneShader.DEFINITION)
