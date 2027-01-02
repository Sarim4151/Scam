package com.hinnka.mycamera.raw

/**
 * JP2499 DRT (`JP_2499_DRT`) scene-linear display transform in GLSL (Rec.2020 working space).
 * Reference: Juan Pablo Zambrano (`JuanPabloZambrano/DCTL`, `2499_DRT`).
 *
 * Features ACES Reference Gamut Compression, Abney-effect primary inset + subtle hue rotation
 * (prevents salmon reds and neon-yellow sunsets), rich filmic shadow density, graceful highlight
 * purity attenuation, and exact outset + OkLCh gamut mapping.
 */
internal object Jp2499ToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
        """.trimIndent(),
        engineFunctions = """
            ${AcesGamutCompressGlsl.GLSL_FUNCTIONS}
            ${OklabGamutMapGlsl.GLSL_FUNCTIONS}

            vec3 applyJp2499(vec3 rec2020) {
                // 1. Protect extreme narrow-band primaries from negative clipping
                vec3 rgb = applyAcesGamutCompress(rec2020);

                // 2. Darktable/AgX-style primary inset + gentle Abney rotation (column-major, row-sum == 1.0)
                // Gently rotates bright red toward orange and blue away from magenta under compression.
                const mat3 jpInset = mat3(
                    0.82, 0.05, 0.03,
                    0.12, 0.87, 0.08,
                    0.06, 0.08, 0.89
                );
                vec3 inset = max(jpInset * rgb, vec3(0.0));

                // 3. 2499 weighted luminance norm + filmic S-curve
                float maxCh = max(inset.r, max(inset.g, inset.b));
                float luma = dot(inset, vec3(0.2627, 0.6780, 0.0593));
                float norm = max(mix(luma, maxCh, 0.35), 1e-6);

                // Rich filmic S-curve with exact asymptote 1.000 anchored at middle gray (0.18 -> 0.461 sRGB),
                // deep blacks, punchy midtones, and smooth 6.5+ EV highlight rolloff (no hard clip).
                const float contrast = 1.32;
                const float pivot = 0.439719;
                const float toeStrength = 0.015;
                float nPow = pow(norm, contrast);
                float base = nPow / (nPow + pivot);
                float curved = clamp(((base * base) / (base + toeStrength)) * (1.0 + toeStrength), 0.0, 1.0);

                // 4. Purity attenuation (graceful highlight rolloff while keeping rich skin/foliage midtones)
                vec3 ratio = inset / norm;
                float hlAtten = pow(smoothstep(0.58, 1.0, curved), 1.5) * 0.75;
                vec3 attenRatio = mix(ratio, vec3(1.0), hlAtten);
                vec3 toned = attenRatio * curved;

                // 5. Exact mathematical inverse of jpInset (zero neutral/skin tint shift)
                const mat3 jpOutset = mat3(
                     1.231991, -0.067544, -0.035456,
                    -0.163645,  1.167977, -0.099471,
                    -0.068346, -0.100433,  1.134927
                );
                vec3 outRec2020 = jpOutset * toned;

                // 6. Subtle filmic saturation preservation + target-gamut OkLCh mapping (sRGB/P3 aware)
                vec3 lab = linearRec2020ToOklab(outRec2020);
                lab.yz *= mix(1.12, 0.98, smoothstep(0.78, 0.98, lab.x));
                return gamutMapOklchToTarget(oklabToLinearRec2020(lab), uOutputTransform);
            }

            vec3 applyEngineTone(vec3 color) {
                return applyJp2499(color);
            }
        """.trimIndent(),
    )
}

internal class Jp2499ToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, Jp2499ToneShader.DEFINITION)
