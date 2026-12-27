package com.hinnka.mycamera.raw

/**
 * ACES 2.0 Output Transform (simplified Hellwig 2022 JMh perceptual model) in GLSL.
 * Reference: ASWF `aces-core` (`Lib.Academy.OutputTransform.ctl`, `Lib.Academy.Tonescale.ctl`).
 *
 * Applies ACES Reference Gamut Compression in scene-linear Rec.2020, transforms into a
 * perceptual lightness/colorfulness/hue (JMh) space, applies tonescaling strictly to lightness (J),
 * compresses colorfulness (M) analytically while locking hue (h), and finishes with OkLCh gamut mapping.
 */
internal object Aces2ToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
        """.trimIndent(),
        engineFunctions = """
            ${AcesGamutCompressGlsl.GLSL_FUNCTIONS}
            ${OklabGamutMapGlsl.GLSL_FUNCTIONS}

            float aces2Tonescale(float y) {
                // ACES 2.0 parametric Michaelis-Menten tonescale with exact asymptote 1.000
                // Anchored: 0.18 -> 0.1800 linear (0.461 sRGB); smooth 6.5+ EV highlight rolloff (no hard clip).
                const float n = 1.18;
                const float t1 = 0.009;
                const float s2 = 0.574810;
                if (y <= 1e-6) return 0.0;
                float num = pow(y, n);
                float ts = num / (num + s2);
                float toe = (ts * ts) / (ts + t1);
                if (toe <= 1e-6) return 0.0;
                return clamp(toe * (1.0 + t1), 0.0, 1.0);
            }

            vec3 applyAces2(vec3 rec2020) {
                // 1. Pre-condition narrow-band LEDs / extreme gamut colors
                vec3 rgb = applyAcesGamutCompress(rec2020);

                // 2. Transform into perceptual JMh-like space (Oklab L = J-proxy, C = M-proxy, h locked)
                vec3 lab = linearRec2020ToOklab(rgb);
                float J_in = max(lab.x, 0.0);
                float C_in = length(lab.yz);
                vec2 hDir = (C_in > 1e-6) ? (lab.yz / C_in) : vec2(0.0);

                // 3. Apply tonescale strictly to true BT.2020 luminance (prevents blue/red error vs Oklab L^3)
                float yIn = max(dot(rgb, vec3(0.2627, 0.6780, 0.0593)), 0.0);
                float yOut = aces2Tonescale(yIn);
                float J_out = okCbrt(yOut);

                // 4. Analytical hue-locked colorfulness rolloff in highlights & deep shadows (guards bright blue LEDs)
                float maxCh = max(rgb.r, max(rgb.g, rgb.b));
                float hlDriver = max(J_out, maxCh / (maxCh + 1.0));
                float hlRolloff = 1.0 - smoothstep(0.70, 0.995, hlDriver) * 0.85;
                float shRolloff = smoothstep(0.0, 0.12, J_out);
                float chromaScale = (J_in > 1e-5) ? clamp(J_out / J_in, 0.55, 1.35) : 1.0;
                float C_out = C_in * mix(1.0, chromaScale, 0.45) * hlRolloff * mix(0.75, 1.0, shRolloff);

                // 5. Reconstruct linear Rec.2020 & apply OkLCh gamut mapping before uOutputTransform
                vec3 outRec2020 = oklabToLinearRec2020(vec3(J_out, hDir * C_out));
                return gamutMapOklchRec2020(outRec2020);
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyAces2(color);
            }
        """.trimIndent(),
    )
}

internal class Aces2ToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, Aces2ToneShader.DEFINITION)
