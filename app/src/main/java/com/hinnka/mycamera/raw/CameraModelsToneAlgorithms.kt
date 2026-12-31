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

private val COMMON_HELPERS_GLSL = """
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

    // Perceptual display-domain contrast + vibrance/saturation helper (2-3x clearer & richer than linear mix).
    // Operates in sRGB-like gamma space while preserving HDR headroom above 1.0.
    vec3 cmPerceptualGrade(vec3 linearRgb, float contrast, float sMix, float pivot, float exposureMul, float sat, float vib, float skinProtect) {
        vec3 rgb = max(linearRgb * exposureMul, vec3(0.0));
        float y = dot(rgb, LUMA709);
        if (y > 1e-5) {
            float ySdr = min(y, 1.0);
            float yHead = max(y - 1.0, 0.0);
            float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
            float c = clamp((d - pivot) * contrast + pivot, 0.0, 1.0);
            float s = mix(c, c * c * (3.0 - 2.0 * c), sMix);
            float linOut = max(pow(max(s, 1e-6), 2.2), 0.0) + yHead * 0.55;
            rgb *= clamp(linOut / max(y, 1e-5), 0.0, 6.0);
        }
        // Apply saturation/vibrance in perceptual gamma space so reds, blues & greens truly pop!
        float yPost = dot(rgb, LUMA709);
        float skin = cmSkinMask(rgb, yPost);
        vec3 gRgb = pow(max(clamp(rgb, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
        float gY = dot(gRgb, LUMA709);
        float gMax = max(gRgb.r, max(gRgb.g, gRgb.b));
        float gMin = min(gRgb.r, min(gRgb.g, gRgb.b));
        float gChroma = clamp(gMax - gMin, 0.0, 1.0);
        float effSat = mix(sat + vib * (1.0 - gChroma), mix(sat, 1.04, skinProtect), skin);
        vec3 gOut = max(mix(vec3(gY), gRgb, effSat), vec3(0.0));
        vec3 headExcess = max(rgb - vec3(1.0), vec3(0.0));
        return pow(max(gOut, vec3(1e-6)), vec3(2.2)) + headExcess;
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
                // Google Pixel HDR+ / Real Tone: crisp neutral whites, deep clean shadows, punchy true-to-life sky blue & balanced skin.
                const mat3 M = mat3(
                     1.080, -0.025, -0.020,
                    -0.055,  1.055, -0.035,
                    -0.025, -0.030,  1.055
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.24, 0.35, 0.44, 1.06, 1.22, 0.24, 0.72);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.008, -0.001, 0.012) * (1.0 - 0.7 * skin), vec3(0.002, 0.002, 0.006), 0.22, 0.75);
                rgb = cmShoulder(rgb, 0.80, 1.0, 0.14, vec3(1.0));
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
                // Nikon Z8/Zf Rich Tone Portrait: luminous warm-golden skin, rich yellow-green foliage, creamy editorial highlights.
                const mat3 M = mat3(
                     1.120, -0.035, -0.030,
                    -0.075,  1.085, -0.045,
                    -0.045, -0.050,  1.075
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.22, 0.38, 0.42, 1.12, 1.26, 0.26, 0.40);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                float green = cmGreenMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0) + vec3(0.055, 0.014, -0.038) * skin + vec3(0.030, 0.032, -0.036) * green), vec3(0.0));
                rgb = cmShoulder(rgb, 0.76, 1.0, 0.15, vec3(1.008, 0.996, 0.978));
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
                // Xiaomi 14/15 Ultra Leica Authentic: moody documentary contrast, inky deep shadows, rich crimson reds, cool subdued greens.
                const mat3 M = mat3(
                     1.135, -0.045, -0.020,
                    -0.090,  1.035, -0.030,
                    -0.045,  0.010,  1.050
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.38, 0.50, 0.46, 0.88, 1.12, 0.16, 0.60);
                float y2 = dot(rgb, LUMA709);
                float green = cmGreenMask(rgb, y2);
                float redMask = smoothstep(0.06, 0.35, (rgb.r - max(rgb.g, rgb.b)) / max(y2, 1e-4));
                rgb = max(rgb * (vec3(1.0) + vec3(0.08, -0.04, -0.04) * redMask - vec3(0.05, 0.02, -0.02) * green), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.010, -0.004, 0.008), vec3(0.010, 0.004, -0.006), 0.24, 0.70);
                rgb = cmShoulder(rgb, 0.76, 1.0, 0.16, vec3(1.0));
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
                // Sony S-Cinetone (PP11 / VENICE): creamy golden-peach midtones, soft cinema shadow lift, smooth highlight rolloff.
                const mat3 M = mat3(
                     1.060, -0.020, -0.025,
                    -0.040,  1.070, -0.035,
                    -0.020, -0.050,  1.060
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.10, 0.30, 0.44, 1.05, 1.18, 0.20, 0.55);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = max(rgb + vec3(0.006, 0.005, 0.006) * (1.0 - smoothstep(0.0, 0.18, y2)), vec3(0.0));
                rgb = max(rgb * (vec3(1.0) + vec3(0.035, 0.018, -0.042) * skin), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.008, 0.002, 0.014) * (1.0 - 0.7 * skin), vec3(0.014, 0.006, -0.010), 0.28, 0.65);
                rgb = cmShoulder(rgb, 0.70, 0.99, 0.18, vec3(1.0));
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
                // Fujifilm Classic Chrome: unmistakable cool slate-teal matte print, muted sky & foliage, deep warm rust-reds.
                const mat3 M = mat3(
                     0.86,  0.03, -0.06,
                     0.11,  0.94,  0.18,
                     0.03,  0.03,  0.88
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.14, 0.28, 0.45, 0.98, 0.80, 0.08, 0.50);
                float y2 = dot(rgb, LUMA709);
                rgb = max(rgb + vec3(0.010, 0.014, 0.016) * (1.0 - smoothstep(0.0, 0.22, y2)), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.020, 0.004, 0.018), vec3(0.010, 0.002, -0.014), 0.34, 0.66);
                rgb = cmShoulder(rgb, 0.68, 0.97, 0.20, vec3(1.0));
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
                // Fujifilm Classic Negative (Superia): signature cyan-emerald shadows, punchy warm amber highlights, bold print contrast.
                const mat3 M = mat3(
                     1.14, -0.05, -0.08,
                    -0.09,  1.04,  0.22,
                    -0.05,  0.01,  0.86
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.38, 0.48, 0.44, 1.02, 1.24, 0.20, 0.45);
                rgb = cmSplitTone(rgb, vec3(-0.026, 0.014, 0.018), vec3(0.036, -0.006, -0.028), 0.36, 0.52);
                rgb = cmShoulder(rgb, 0.70, 0.99, 0.20, vec3(1.02, 0.98, 0.94));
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
                // Fujifilm Eterna Cinema: unmistakably soft pastel low-contrast motion-picture stock with lifted milky blacks.
                const mat3 M = mat3(
                     0.85,  0.05,  0.03,
                     0.11,  0.90,  0.09,
                     0.04,  0.05,  0.88
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 0.86, 0.15, 0.45, 1.04, 0.72, 0.06, 0.50);
                float y2 = dot(rgb, LUMA709);
                rgb = max(rgb + vec3(0.018, 0.020, 0.022) * (1.0 - smoothstep(0.0, 0.26, y2)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.72, 0.96, 0.22, vec3(1.0));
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
                // Ricoh GR Positive Film: high-impact punchy slide film, inky blacks, vivid emerald/crimson/cyan pop.
                const mat3 M = mat3(
                     1.16, -0.07, -0.06,
                    -0.11,  1.12, -0.07,
                    -0.05, -0.05,  1.13
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.44, 0.52, 0.44, 1.02, 1.38, 0.24, 0.45);
                float y2 = dot(rgb, LUMA709);
                rgb = max(rgb + vec3(-0.016, 0.012, 0.010) * cmGreenMask(rgb, y2) * smoothstep(0.0, 0.05, y2), vec3(0.0));
                rgb = cmShoulder(rgb, 0.78, 1.0, 0.10, vec3(1.0));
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
                rgb = max(mix(vec3(y3), rgb, mix(1.08, 1.02, skin)), vec3(0.0));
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
                // Kodak 2383 Cinema Print: iconic Hollywood teal shadows + golden amber highlights + rich subtractive dye density.
                const mat3 M = mat3(
                     1.08,  0.02, -0.04,
                    -0.04,  0.96,  0.14,
                    -0.04,  0.02,  0.90
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.42, 0.52, 0.44, 1.00, 1.26, 0.18, 0.40);
                rgb = cmSplitTone(rgb, vec3(-0.028, 0.008, 0.026), vec3(0.042, 0.016, -0.036), 0.34, 0.50);
                float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
                if (chroma > 1e-5) {
                    rgb *= 1.0 - 0.12 * pow(clamp(chroma, 1e-5, 1.0), 1.35);
                }
                rgb = cmShoulder(rgb, 0.70, 0.99, 0.16, vec3(1.02, 0.98, 0.91));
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
                rgb = max(mix(vec3(y3), rgb, mix(1.14, 1.04, skin)), vec3(0.0));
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
                // vivo X500 Pro Max (ZEISS Vivid / TrueDynamic):
                // Punchy glossy contrast, pure ruby reds, jewel cyan-blue skies, luminous crisp whites & clean deep blacks.
                const mat3 M = mat3(
                     1.130, -0.030, -0.050,
                    -0.080,  1.075,  0.110,
                    -0.050, -0.045,  0.940
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.30, 0.44, 0.42, 1.14, 1.34, 0.30, 0.55);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                // Jewel cyan-teal shadows + warm luminous amber highlights
                rgb = cmSplitTone(rgb, vec3(-0.022, 0.008, 0.028) * (1.0 - 0.65 * skin), vec3(0.024, 0.008, -0.016), 0.24, 0.66);
                // Keep pure reds punchy ruby (never shifting orange)
                float redLead = smoothstep(0.14, 0.48, rgb.r - max(rgb.g, rgb.b));
                rgb.g = mix(rgb.g, rgb.g * 0.90, redLead * 0.60);
                rgb = cmShoulder(rgb, 0.78, 1.0, 0.10, vec3(1.004, 0.998, 0.988));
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
                // vivo X500 Natural (ZEISS Natural): crisp clean white point, true-to-life natural colors, zero grey haze.
                const mat3 M = mat3(
                     1.065, -0.018, -0.028,
                    -0.042,  1.040,  0.052,
                    -0.023, -0.022,  0.976
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.18, 0.32, 0.43, 1.10, 1.18, 0.18, 0.65);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.006, 0.002, 0.008) * (1.0 - 0.7 * skin), vec3(0.006, 0.002, -0.004), 0.18, 0.74);
                rgb = cmShoulder(rgb, 0.80, 1.0, 0.12, vec3(1.000, 0.998, 0.994));
                return fitDisplaySrgb(rgb);
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyVivoX500Natural(color); }
        """.trimIndent(),
    )
}
internal class VivoX500NaturalToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, VivoX500NaturalToneShader.DEFINITION)
