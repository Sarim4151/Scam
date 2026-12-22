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
            ${AcesGamutCompressGlsl.GLSL_FUNCTIONS}
            ${OklabGamutMapGlsl.GLSL_FUNCTIONS}

            vec3 applyOpenDrt(vec3 rec2020) {
                vec3 rgb = applyAcesGamutCompress(rec2020);

                // 1. OpenDRT inset / purity compression in linear Rec.2020 (column-major, row-sum == 1.0)
                const mat3 openDrtInset = mat3(
                    0.78, 0.06, 0.04,
                    0.14, 0.84, 0.10,
                    0.08, 0.10, 0.86
                );
                vec3 insetRgb = max(openDrtInset * rgb, vec3(0.0));

                // 2. Perceptual weighted norm (OpenDRT v1.1.0 style luminance norm)
                float maxCh = max(insetRgb.r, max(insetRgb.g, insetRgb.b));
                float luma = dot(insetRgb, vec3(0.2627, 0.6780, 0.0593));
                float norm = mix(luma, maxCh, 0.42);
                norm = max(norm, 1e-6);

                // 3. Michaelis-Menten tone scale with exact asymptote 1.000 anchored at 0.18 -> 0.461 sRGB,
                // open smooth shadows, and a broad gentle 6.5+ EV highlight shoulder (no hard clip).
                const float contrast = 1.05;
                const float flare = 0.005;
                const float lp = 0.732806;
                float nPow = pow(norm, contrast);
                float ts = nPow / (nPow + lp);
                float toe = (ts * ts) / (ts + flare);
                float tonedNorm = clamp(toe * (1.0 + flare), 0.0, 1.0);

                // 4. Hue-preserving highlight desaturation / smooth chromaticity rolloff
                vec3 ratio = insetRgb / norm;
                float dechroma = smoothstep(0.38, 0.96, tonedNorm);
                vec3 desatRatio = mix(ratio, vec3(1.0), dechroma * 0.72);
                vec3 toned = desatRatio * tonedNorm;

                // 5. Exact mathematical inverse of openDrtInset (zero neutral/skin hue cast)
                const mat3 openDrtOutset = mat3(
                     1.302853, -0.087052, -0.050475,
                    -0.205560,  1.220922, -0.132407,
                    -0.097293, -0.133870,  1.182882
                );
                vec3 outRec2020 = max(openDrtOutset * toned, vec3(0.0));

                // 6. Hue- and lightness-locked OkLCh gamut map before uOutputTransform
                return gamutMapOklchRec2020(outRec2020);
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyOpenDrt(color);
            }
        """.trimIndent(),
    )
}

internal class OpenDrtToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OpenDrtToneShader.DEFINITION)
