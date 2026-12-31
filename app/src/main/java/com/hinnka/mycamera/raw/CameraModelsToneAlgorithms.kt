package com.hinnka.mycamera.raw

/**
 * Eleven research-backed camera & cinema rendering engines calibrated from published
 * color science, transfer curves (ARRI LogC3, RED Log3G10, Kodak 2383 density),
 * and D65-neutral 3×3 matrices (every matrix strictly row-sum = 1.000).
 *
 * All shaders preserve strict GLSL ES 3.00 safety:
 * - Zero unguarded pow(0, x) or division by zero
 * - Luma-normalized skin/green masks so deep skin tones are protected
 * - Black-gated split-tones so true blacks remain clean & neutral
 * - Smooth photographic highlight shoulders (never glowing/clipped)
 */

private const val COMMON_HELPERS_GLSL = """
    ${RawDisplayGamut.GLSL}
    const vec3 LUMA709 = vec3(0.2126, 0.7152, 0.0722);

    float cmSkinMask(vec3 rgb, float y) {
        float invY = 1.0 / max(y, 1e-4);
        float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
        float chromaN = chroma * invY;
        return smoothstep(0.0, 0.35, (rgb.r - rgb.b) * invY) *
            (1.0 - smoothstep(0.25, 0.75, abs((rgb.r - rgb.g) - (rgb.g - rgb.b)) * invY)) *
            smoothstep(0.04, 0.25, chromaN) * (1.0 - smoothstep(0.75, 1.35, chromaN)) *
            smoothstep(0.005, 0.03, y);
    }

    float cmGreenMask(vec3 rgb, float y) {
        float invY = 1.0 / max(y, 1e-4);
        float ex = max(rgb.g - max(rgb.r, rgb.b), 0.0) * invY;
        return smoothstep(0.05, 0.45, ex) * smoothstep(0.005, 0.03, y);
    }

    vec3 cmShoulder(vec3 rgb, float knee, float ceiling, float desatAmt, vec3 targetWhite) {
        float luma = dot(rgb, LUMA709);
        float peak = max(rgb.r, max(rgb.g, rgb.b));
        float driver = max(luma, peak);
        if (driver > knee) {
            float excess = driver - knee;
            float head = max(ceiling - knee, 1e-4);
            float rolled = knee + head * (excess / (excess + head));
            float desat = smoothstep(knee + 0.03, ceiling - 0.02, rolled) * desatAmt;
            vec3 chromaDir = rgb / max(driver, 1e-5);
            rgb = mix(chromaDir, targetWhite, desat) * rolled;
        }
        return rgb;
    }

    vec3 cmSplitTone(vec3 rgb, vec3 shTint, vec3 hiTint, float shEnd, float hiStart) {
        float y = clamp(dot(rgb, LUMA709), 0.0, 1.0);
        float shW = smoothstep(0.0, 0.025, y) * (1.0 - smoothstep(0.025, shEnd, y));
        float hiW = smoothstep(hiStart, 0.96, y);
        return max(rgb + shTint * shW + hiTint * hiW, vec3(0.0));
    }

    float cmScurve(float y, float contrast) {
        if (y <= 1e-5) return 0.0;
        return 0.18 * pow(y / 0.18, contrast);
    }
"""

// 1. Google Pixel HDR+ / Real Tone (Pixel 9 Pro / 10)
internal object GooglePixelHdrToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyGooglePixelHdr(vec3 linearSrgb) {
                // D65-neutral row-sum = 1.000 (column-major)
                const mat3 M = mat3(
                     1.045, -0.020, -0.015,
                    -0.030,  1.040, -0.025,
                    -0.015, -0.020,  1.040
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) rgb *= (cmScurve(y, 1.08) + 0.002 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.08, y))) / y;
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.004, 0.0, 0.006) * (1.0 - 0.65 * skin), vec3(0.0), 0.20, 0.75);
                float y3 = dot(rgb, LUMA709);
                float sat = mix(1.08, 1.03, skin) * mix(0.88, 1.0, smoothstep(0.0, 0.03, y3));
                rgb = max(mix(vec3(y3), rgb, sat), vec3(0.0));
                rgb = cmShoulder(rgb, 0.76, 1.0, 0.18, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyGooglePixelHdr(color); }
        """.trimIndent(),
    )
}
internal class GooglePixelHdrToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, GooglePixelHdrToneShader.DEFINITION)

// 2. Nikon Z8 / Zf Rich Tone Portrait (EXPEED 7)
internal object NikonRichPortraitToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyNikonRichPortrait(vec3 linearSrgb) {
                const mat3 M = mat3(
                     1.060, -0.025, -0.015,
                    -0.040,  1.055, -0.035,
                    -0.020, -0.030,  1.050
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) rgb *= (cmScurve(y, 1.12) * 1.028) / y;
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                float green = cmGreenMask(rgb, y2);
                // Warm-neutral skin separation & subtle Nikon yellow-green foliage warmth
                rgb = max(rgb * (vec3(1.0) + vec3(0.022, 0.004, -0.016) * skin + vec3(0.012, 0.016, -0.018) * green), vec3(0.0));
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, 1.09 + 0.02 * skin + 0.04 * green), vec3(0.0));
                rgb = cmShoulder(rgb, 0.72, 1.0, 0.18, vec3(1.0, 0.995, 0.985));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyNikonRichPortrait(color); }
        """.trimIndent(),
    )
}
internal class NikonRichPortraitToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, NikonRichPortraitToneShader.DEFINITION)

// 3. Xiaomi 14/15 Ultra Leica Authentic
internal object XiaomiLeicaAuthToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyXiaomiLeicaAuth(vec3 linearSrgb) {
                const mat3 M = mat3(
                     1.050, -0.020, -0.010,
                    -0.030,  1.015, -0.020,
                    -0.020,  0.005,  1.030
                );
                // -0.25 EV authentic documentary weighting
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0)) * 0.84;
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 1.24) * (1.0 - 0.03 * exp(-y * 12.0));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                float green = cmGreenMask(rgb, y2);
                float redMask = smoothstep(0.08, 0.40, (rgb.r - max(rgb.g, rgb.b)) / max(y2, 1e-4));
                rgb = max(rgb * (vec3(1.0) + vec3(0.018, 0.005, -0.012) * skin - vec3(0.03) * redMask * 0.5), vec3(0.0));
                float y3 = dot(rgb, LUMA709);
                float sat = 1.04 - 0.05 * green + 0.08 * redMask;
                rgb = max(mix(vec3(y3), rgb, sat), vec3(0.0));
                rgb = cmShoulder(rgb, 0.74, 1.0, 0.18, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyXiaomiLeicaAuth(color); }
        """.trimIndent(),
    )
}
internal class XiaomiLeicaAuthToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, XiaomiLeicaAuthToneShader.DEFINITION)

// 4. Sony S-Cinetone (PP11 / VENICE lineage)
internal object SonySCinetoneToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applySonySCinetone(vec3 linearSrgb) {
                const mat3 M = mat3(
                     1.03, -0.01, -0.02,
                    -0.02,  1.04, -0.02,
                    -0.01, -0.03,  1.04
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 1.12) + 0.006 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.10, y));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                // Pull excess magenta slightly toward I-line peach in skin tones
                rgb = max(rgb * (vec3(1.0) + vec3(0.012, 0.006, -0.018) * skin), vec3(0.0));
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, mix(1.08, 1.02, skin)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.68, 0.99, 0.20, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applySonySCinetone(color); }
        """.trimIndent(),
    )
}
internal class SonySCinetoneToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, SonySCinetoneToneShader.DEFINITION)

// 5. Fujifilm Classic Chrome (Documentary matte print)
internal object FujifilmClassicChromeToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyFujiClassicChrome(vec3 linearSrgb) {
                const mat3 M = mat3(
                     0.90,  0.02, -0.04,
                     0.08,  0.96,  0.12,
                     0.02,  0.02,  0.92
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 1.05) + 0.008 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.22, y));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.006, 0.002, 0.006) * (1.0 - 0.6 * skin), vec3(0.0), 0.30, 0.72);
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, 0.94), vec3(0.0));
                rgb = cmShoulder(rgb, 0.68, 0.98, 0.18, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyFujiClassicChrome(color); }
        """.trimIndent(),
    )
}
internal class FujifilmClassicChromeToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, FujifilmClassicChromeToneShader.DEFINITION)

// 6. Fujifilm Classic Negative (Fujicolor Superia cyan-green/amber split)
internal object FujifilmClassicNegToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyFujiClassicNeg(vec3 linearSrgb) {
                const mat3 M = mat3(
                     1.06, -0.04, -0.06,
                    -0.04,  1.02,  0.14,
                    -0.02,  0.02,  0.92
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 1.30) + 0.008 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.14, y));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                // Signature 3D split: cyan-green shadows, warm amber-magenta highlights
                rgb = cmSplitTone(
                    rgb,
                    vec3(-0.006, 0.003, 0.004) * (1.0 - 0.65 * skin),
                    vec3(0.012, -0.003, -0.008),
                    0.32,
                    0.56
                );
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, 1.07 - 0.08 * cmGreenMask(rgb, y3)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.68, 0.99, 0.22, vec3(1.0, 0.985, 0.965));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyFujiClassicNeg(color); }
        """.trimIndent(),
    )
}
internal class FujifilmClassicNegToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, FujifilmClassicNegToneShader.DEFINITION)

// 7. Fujifilm Eterna (Cinema soft low-chroma)
internal object FujifilmEternaToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyFujiEterna(vec3 linearSrgb) {
                const mat3 M = mat3(
                     0.88,  0.04,  0.02,
                     0.09,  0.92,  0.07,
                     0.03,  0.04,  0.91
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 0.90) + 0.006 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.24, y));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y2), rgb, 0.88), vec3(0.0));
                rgb = cmShoulder(rgb, 0.72, 0.99, 0.18, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyFujiEterna(color); }
        """.trimIndent(),
    )
}
internal class FujifilmEternaToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, FujifilmEternaToneShader.DEFINITION)

// 8. Ricoh GR III Positive Film (Punchy slide street photography)
internal object RicohPositiveFilmToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyRicohPositiveFilm(vec3 linearSrgb) {
                const mat3 M = mat3(
                     1.10, -0.05, -0.04,
                    -0.07,  1.08, -0.05,
                    -0.03, -0.03,  1.09
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 1.36) * (1.0 - 0.025 * exp(-y * 14.0));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                float green = cmGreenMask(rgb, y2);
                rgb = max(rgb + vec3(-0.008, 0.005, 0.004) * green * smoothstep(0.0, 0.05, y2), vec3(0.0));
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, 1.16), vec3(0.0));
                rgb = cmShoulder(rgb, 0.78, 1.0, 0.14, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyRicohPositiveFilm(color); }
        """.trimIndent(),
    )
}
internal class RicohPositiveFilmToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, RicohPositiveFilmToneShader.DEFINITION)

// 9. ARRI LogC3 / Reveal Display (Alexa Mini LF)
internal object ArriRevealToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            float arriLogC3(float x) {
                const float cut = 0.010591;
                const float a = 5.555556;
                const float b = 0.052272;
                const float c = 0.247190;
                const float d = 0.385537;
                const float e = 5.367655;
                const float f = 0.092809;
                float sx = max(x, 0.0);
                return (sx > cut) ? (c * log(max(a * sx + b, 1e-6)) / 2.30258509 + d) : (e * sx + f);
            }
            vec3 applyArriReveal(vec3 linearSrgb) {
                const mat3 M = mat3(
                     0.945, 0.020, 0.010,
                     0.040, 0.960, 0.030,
                     0.015, 0.020, 0.960
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float lc = arriLogC3(y);
                    // Wide-latitude display S-curve anchored at LogC3 18% grey (0.391)
                    float centered = clamp((lc - 0.391) * 1.42 + 0.5, 0.0, 1.0);
                    float s = centered * centered * (3.0 - 2.0 * centered);
                    float c0 = clamp((arriLogC3(0.0) - 0.391) * 1.42 + 0.5, 0.0, 1.0);
                    float s0 = c0 * c0 * (3.0 - 2.0 * c0);
                    float toe = smoothstep(0.0, 0.015, y);
                    float rawLin = max(pow(max(s, 1e-6), 2.2) - pow(max(s0, 1e-6), 2.2), 0.0) * 0.99;
                    float linOut = (0.0005 + rawLin) * toe;
                    float gain = clamp(linOut / max(y, 1e-5), 0.0, 6.0);
                    rgb *= gain;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.004, -0.001, 0.005) * (1.0 - 0.6 * skin), vec3(0.0), 0.16, 0.72);
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, mix(1.02, 1.00, skin)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.90, 1.0, 0.14, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyArriReveal(color); }
        """.trimIndent(),
    )
}
internal class ArriRevealToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, ArriRevealToneShader.DEFINITION)

// 10. Kodak 2383 Print Film Emulation (H-1-2383 inspired)
internal object Kodak2383ToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyKodak2383(vec3 linearSrgb) {
                const mat3 M = mat3(
                     0.955, 0.035, 0.015,
                     0.035, 0.945, 0.055,
                     0.010, 0.020, 0.930
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float shaped = cmScurve(y, 1.48) * (1.0 - 0.03 * exp(-y * 14.0));
                    rgb *= shaped / y;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                // Signature 2383 cool teal-slate blacks + warm golden highlights
                rgb = cmSplitTone(
                    rgb,
                    vec3(-0.005, 0.001, 0.005) * (1.0 - 0.65 * skin),
                    vec3(0.012, 0.004, -0.012),
                    0.28,
                    0.54
                );
                // Subtractive dye density: rich saturated colors darken naturally instead of glowing
                float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, 1.10), vec3(0.0));
                if (chroma > 1e-5) {
                    rgb *= 1.0 - 0.10 * pow(clamp(chroma, 1e-5, 1.0), 1.35);
                }
                rgb = cmShoulder(rgb, 0.68, 0.985, 0.18, vec3(1.0, 0.975, 0.935));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyKodak2383(color); }
        """.trimIndent(),
    )
}
internal class Kodak2383ToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, Kodak2383ToneShader.DEFINITION)

// 11. RED IPP2 (Log3G10 Medium Contrast / Soft Highlight Roll-off)
internal object RedIpp2ToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            float redLog3G10(float x) {
                const float a = 0.224282;
                const float b = 155.975327;
                const float c = 0.01;
                const float g = 15.1927;
                return (x < -c) ? (g * (x + c)) : (a * log(max(b * (x + c) + 1.0, 1e-6)) / 2.30258509);
            }
            vec3 applyRedIpp2(vec3 linearSrgb) {
                const mat3 M = mat3(
                     0.960, 0.015, 0.015,
                     0.025, 0.965, 0.020,
                     0.015, 0.020, 0.965
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float l3 = redLog3G10(y);
                    // Medium Contrast S-curve anchored at Log3G10 18% grey (1/3 = 0.3333)
                    float centered = clamp((l3 - 0.333333) * 1.56 + 0.5, 0.0, 1.0);
                    float s = centered * centered * (3.0 - 2.0 * centered);
                    float c0 = clamp((redLog3G10(0.0) - 0.333333) * 1.56 + 0.5, 0.0, 1.0);
                    float s0 = c0 * c0 * (3.0 - 2.0 * c0);
                    float toe = smoothstep(0.0, 0.015, y);
                    float rawLin = max(pow(max(s, 1e-6), 2.2) - pow(max(s0, 1e-6), 2.2), 0.0) * 0.99;
                    float linOut = (0.0003 + rawLin) * toe;
                    float gain = clamp(linOut / max(y, 1e-5), 0.0, 6.0);
                    rgb *= gain;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.002, 0.0, 0.003) * (1.0 - 0.6 * skin), vec3(0.0), 0.10, 0.80);
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, mix(1.08, 1.02, skin)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.90, 1.0, 0.14, vec3(1.0));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyRedIpp2(color); }
        """.trimIndent(),
    )
}
internal class RedIpp2ToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, RedIpp2ToneShader.DEFINITION)

// 12. vivo X500 Pro Max (Reference-matched Telephoto Wildlife / Cyan-Teal vs. Amber-Orange)
internal object VivoX500ProMaxToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyVivoX500ProMax(vec3 linearSrgb) {
                // Reference-matched vivo X500 Pro Max (MIUI screenshots + ZEISS Vivid/Textured):
                // - Pure punchy ruby reds (never clipping into orange)
                // - Rich emerald greens (grounded, never neon)
                // - Luminous jewel cyan-blue skies
                // - Organic, protected warm skin tones
                // D65-neutral column-major 3x3 (every GLSL row sum = 1.000):
                //   Row0: 1.095 - 0.056 - 0.039 = 1.000
                //   Row1: -0.024 + 1.060 - 0.036 = 1.000
                //   Row2: -0.042 + 0.082 + 0.960 = 1.000
                const mat3 M = mat3(
                     1.095, -0.024, -0.042,
                    -0.056,  1.060,  0.082,
                    -0.039, -0.036,  0.960
                );
                // Exposure compensation (-0.10 EV) is applied by RawRenderingEngine.defaultExposureCompensationEv
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    // Punchy display-pivoted S-curve with HDR headroom preserved (never hard-clips highlights at 1.0)
                    float ySdr = min(y, 1.0);
                    float yHead = max(y - 1.0, 0.0);
                    float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                    float c = clamp((d - 0.43) * 1.22 + 0.43, 0.0, 1.0);
                    float s = mix(c, c * c * (3.0 - 2.0 * c), 0.42);
                    float toe = smoothstep(0.0, 0.012, y);
                    float linOut = max(pow(max(s, 1e-6), 2.2), 0.0) * toe + yHead * 0.65;
                    float gain = clamp(linOut / max(y, 1e-5), 0.0, 5.5);
                    rgb *= gain;
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                // Jewel cyan-teal shadow depth + warm luminous amber-gold highlight split
                rgb = cmSplitTone(
                    rgb,
                    vec3(-0.014, 0.005, 0.019) * (1.0 - 0.65 * skin),
                    vec3(0.014, 0.005, -0.010),
                    0.20,
                    0.68
                );
                // Stronger selective vibrance + pop saturation (linear RGB needs ~1.20x for true visual pop)
                float y3 = dot(rgb, LUMA709);
                float maxC = max(rgb.r, max(rgb.g, rgb.b));
                float minC = min(rgb.r, min(rgb.g, rgb.b));
                float chroma = clamp(maxC - minC, 0.0, 1.0);
                float vibBoost = 1.0 + 0.34 * (1.0 - chroma);
                float sat = mix(1.20 * vibBoost, 1.05, skin);
                rgb = max(mix(vec3(y3), rgb, sat), vec3(0.0));
                // Protect pure reds from hue-shifting orange at high luminance
                float redLead = smoothstep(0.16, 0.52, rgb.r - max(rgb.g, rgb.b));
                rgb.g = mix(rgb.g, rgb.g * 0.94, redLead * 0.55);
                // Smooth TrueDynamic / T* filmic highlight shoulder starting at 0.72
                rgb = cmShoulder(rgb, 0.72, 1.0, 0.14, vec3(1.004, 0.996, 0.984));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyVivoX500ProMax(color); }
        """.trimIndent(),
    )
}
internal class VivoX500ProMaxToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, VivoX500ProMaxToneShader.DEFINITION)

// 13. vivo X500 Natural (ZEISS Natural — neutral, balanced, softer everyday & portrait rendition)
internal object VivoX500NaturalToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = "uniform mat3 uOutputTransform;",
        engineFunctions = """
            $COMMON_HELPERS_GLSL
            vec3 applyVivoX500Natural(vec3 linearSrgb) {
                const mat3 M = mat3(
                     1.038, -0.012, -0.018,
                    -0.022,  1.024,  0.032,
                    -0.016, -0.012,  0.986
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, LUMA709);
                if (y > 1e-5) {
                    float ySdr = min(y, 1.0);
                    float yHead = max(y - 1.0, 0.0);
                    float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                    float c = clamp((d - 0.44) * 1.08 + 0.44, 0.0, 1.0);
                    float s = mix(c, c * c * (3.0 - 2.0 * c), 0.22);
                    float toe = smoothstep(0.0, 0.008, y);
                    float linOut = max(pow(max(s, 1e-6), 2.2), 0.0) * toe + yHead * 0.65;
                    rgb *= clamp(linOut / max(y, 1e-5), 0.0, 4.5);
                }
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.004, 0.001, 0.006) * (1.0 - 0.7 * skin), vec3(0.004, 0.001, -0.003), 0.14, 0.76);
                float y3 = dot(rgb, LUMA709);
                rgb = max(mix(vec3(y3), rgb, mix(1.07, 1.02, skin)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.76, 1.0, 0.16, vec3(1.000, 0.998, 0.994));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyVivoX500Natural(color); }
        """.trimIndent(),
    )
}
internal class VivoX500NaturalToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, VivoX500NaturalToneShader.DEFINITION)
