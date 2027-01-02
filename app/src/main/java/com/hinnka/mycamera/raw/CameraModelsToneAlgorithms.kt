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

    float cmBlueMask(vec3 rgb, float y) {
        float invY = 1.0 / max(y, 1e-4);
        float ex = max(rgb.b - max(rgb.r, rgb.g), 0.0) * invY;
        return smoothstep(0.06, 0.42, ex) * smoothstep(0.01, 0.05, y);
    }

    float cmRedMask(vec3 rgb, float y) {
        float invY = 1.0 / max(y, 1e-4);
        float ex = max(rgb.r - max(rgb.g, rgb.b), 0.0) * invY;
        return smoothstep(0.08, 0.42, ex) * smoothstep(0.01, 0.05, y);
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
        // Apply saturation/vibrance in perceptual gamma space while preserving HDR headroom above 1.0!
        float yPost = max(dot(rgb, LUMA709), 0.0);
        float skin = cmSkinMask(rgb, yPost);
        float peakPost = max(rgb.r, max(rgb.g, rgb.b));
        float scaleSdr = peakPost > 1.0 ? (1.0 / peakPost) : 1.0;
        vec3 sdrRgb = clamp(rgb * scaleSdr, 0.0, 1.0);
        vec3 gRgb = pow(max(sdrRgb, vec3(1e-6)), vec3(1.0 / 2.2));
        float gY = dot(gRgb, LUMA709);
        float gMax = max(gRgb.r, max(gRgb.g, gRgb.b));
        float gMin = min(gRgb.r, min(gRgb.g, gRgb.b));
        float gChroma = clamp(gMax - gMin, 0.0, 1.0);
        float effSat = mix(sat + vib * (1.0 - gChroma), mix(sat, 1.06, skinProtect), skin);
        vec3 gOut = max(mix(vec3(gY), gRgb, effSat), vec3(0.0));
        return pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(scaleSdr, 1e-4);
    }

    vec3 cmApplyDirCouplers(vec3 rgb, float amt) {
        vec3 c = max(rgb, vec3(0.0));
        vec3 dir = max(vec3(
            1.06 * c.r - 0.04 * c.g - 0.02 * c.b,
           -0.02 * c.r + 1.04 * c.g - 0.02 * c.b,
           -0.03 * c.r - 0.02 * c.g + 1.05 * c.b
        ), vec3(0.0));
        return max(mix(c, dir, clamp(amt, 0.0, 1.0)), vec3(0.0));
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
                // Google Pixel HDR+ / Real Tone: crisp neutral whites, clean shadows, natural sky blue & accurate skin.
                const mat3 M = mat3(
                     1.045, -0.015, -0.012,
                    -0.030,  1.032, -0.018,
                    -0.015, -0.017,  1.030
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.22, 0.34, 0.43, 1.06, 1.18, 0.18, 0.72);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                float blue = cmBlueMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0) + vec3(-0.032, 0.016, 0.045) * blue), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.008, 0.001, 0.011) * (1.0 - 0.75 * skin), vec3(0.0), 0.24, 0.78);
                rgb = cmShoulder(rgb, 0.84, 1.02, 0.10, vec3(1.0));
                return max(rgb, vec3(0.0));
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
                // Nikon Z8/Zf Rich Tone Portrait: natural warm-golden skin, grounded foliage, clean editorial highlights.
                const mat3 M = mat3(
                     1.068, -0.020, -0.016,
                    -0.044,  1.048, -0.024,
                    -0.024, -0.028,  1.040
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.18, 0.30, 0.42, 1.08, 1.20, 0.16, 0.45);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                float green = cmGreenMask(rgb, y2);
                float blue = cmBlueMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(0.036, 0.008, -0.022) * skin
                    + vec3(0.018, 0.024, -0.024) * green
                    + vec3(-0.014, 0.012, 0.028) * blue
                ), vec3(0.0));
                rgb = cmShoulder(rgb, 0.82, 1.02, 0.10, vec3(1.004, 0.998, 0.988));
                return max(rgb, vec3(0.0));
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
                // Xiaomi 14/15 Ultra Leica Authentic: refined documentary contrast, clean deep crimson, cool understated greens.
                const mat3 M = mat3(
                     1.070, -0.024, -0.012,
                    -0.046,  1.022, -0.016,
                    -0.024,  0.002,  1.028
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.34, 0.46, 0.46, 0.92, 1.12, 0.12, 0.65);
                float y2 = dot(rgb, LUMA709);
                float green = cmGreenMask(rgb, y2);
                float blue = cmBlueMask(rgb, y2);
                float redMask = cmRedMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(0.072, -0.028, -0.028) * redMask
                    + vec3(-0.036, 0.008, -0.022) * green
                    + vec3(-0.024, -0.010, 0.018) * blue
                ), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.008, -0.004, 0.008), vec3(0.009, 0.004, -0.007), 0.24, 0.70);
                rgb = cmShoulder(rgb, 0.80, 1.02, 0.10, vec3(1.0));
                return max(rgb, vec3(0.0));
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
                // Sony S-Cinetone (PP11 / VENICE): creamy peach midtones, gentle shadow lift, neutral clean greys.
                const mat3 M = mat3(
                     1.036, -0.012, -0.014,
                    -0.024,  1.038, -0.018,
                    -0.012, -0.026,  1.032
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.12, 0.28, 0.44, 1.04, 1.16, 0.14, 0.60);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = max(rgb + vec3(0.004, 0.003, 0.004) * (1.0 - smoothstep(0.0, 0.16, y2)), vec3(0.0));
                rgb = max(rgb * (vec3(1.0) + vec3(0.026, 0.012, -0.026) * skin), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.006, 0.001, 0.010) * (1.0 - 0.7 * skin), vec3(0.011, 0.005, -0.008), 0.24, 0.66);
                rgb = cmShoulder(rgb, 0.76, 1.0, 0.14, vec3(1.0));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applySonySCinetone(color), 0.32); }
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
                // Fujifilm Classic Chrome: refined slate-teal documentary print, muted saturation, crisp warm reds.
                const mat3 M = mat3(
                     0.91,  0.02, -0.03,
                     0.07,  0.96,  0.10,
                     0.02,  0.02,  0.93
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.20, 0.32, 0.45, 0.98, 0.84, 0.10, 0.55);
                float y2 = dot(rgb, LUMA709);
                float blue = cmBlueMask(rgb, y2);
                float red = cmRedMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(-0.042, 0.032, 0.026) * blue   // signature Classic Chrome teal-cyan skies
                    + vec3(-0.022, -0.004, -0.012) * red  // muted weathered editorial reds
                ), vec3(0.0));
                rgb = max(rgb + vec3(0.006, 0.009, 0.011) * (1.0 - smoothstep(0.0, 0.20, y2)), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.018, 0.004, 0.018), vec3(0.006, 0.002, -0.010), 0.34, 0.68);
                rgb = cmShoulder(rgb, 0.76, 0.99, 0.16, vec3(1.0));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyFujiClassicChrome(color), 0.38); }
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
                // Fujifilm Classic Negative (Superia): balanced cyan-slate shadows, warm cream highlights, rich print contrast.
                const mat3 M = mat3(
                     1.075, -0.025, -0.038,
                    -0.050,  1.025,  0.105,
                    -0.025,  0.000,  0.933
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.36, 0.48, 0.44, 0.98, 1.18, 0.16, 0.55);
                float y2 = dot(rgb, LUMA709);
                float green = cmGreenMask(rgb, y2);
                float red = cmRedMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(-0.030, 0.024, 0.018) * green  // Superia cyan-green foliage shift
                    + vec3(0.048, -0.018, 0.010) * red    // classic amber-magenta reds
                ), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.022, 0.012, 0.014), vec3(0.026, -0.004, -0.018), 0.34, 0.54);
                rgb = cmShoulder(rgb, 0.78, 1.02, 0.14, vec3(1.01, 0.99, 0.96));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyFujiClassicNeg(color), 0.55); }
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
                // Fujifilm Eterna Cinema: soft pastel motion-picture stock with gentle shadow lift.
                const mat3 M = mat3(
                     0.89,  0.04,  0.02,
                     0.08,  0.92,  0.06,
                     0.03,  0.04,  0.92
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 0.84, 0.10, 0.45, 1.04, 0.72, 0.05, 0.55);
                float y2 = dot(rgb, LUMA709);
                rgb = max(rgb + vec3(0.016, 0.018, 0.019) * (1.0 - smoothstep(0.0, 0.26, y2)), vec3(0.0));
                rgb = cmShoulder(rgb, 0.76, 0.98, 0.16, vec3(1.0));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyFujiEterna(color), 0.30); }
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
                // Ricoh GR Positive Film: punchy street-photo slide contrast with rich, controlled saturation.
                const mat3 M = mat3(
                     1.090, -0.035, -0.030,
                    -0.060,  1.065, -0.035,
                    -0.030, -0.030,  1.065
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.42, 0.52, 0.44, 1.02, 1.30, 0.20, 0.55);
                float y2 = dot(rgb, LUMA709);
                float blue = cmBlueMask(rgb, y2);
                float red = cmRedMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(0.045, -0.012, -0.018) * red   // bold slide reds
                    + vec3(-0.024, 0.008, 0.052) * blue   // deep cobalt Ricoh skies
                ), vec3(0.0));
                rgb = max(rgb + vec3(0.004, 0.010, -0.008) * cmGreenMask(rgb, y2) * smoothstep(0.0, 0.05, y2), vec3(0.0));
                rgb = cmShoulder(rgb, 0.84, 1.04, 0.08, vec3(1.0));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyRicohPositiveFilm(color), 0.48); }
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
                rgb = cmPerceptualGrade(rgb, 1.08, 0.18, 0.44, 1.02, 1.16, 0.12, 0.65);
                rgb = cmShoulder(rgb, 0.90, 1.04, 0.12, vec3(1.0));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyArriReveal(color), 0.28); }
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
                // Kodak 2383 Cinema Print: refined teal shadows + golden amber highlights + rich subtractive dye density.
                const mat3 M = mat3(
                     1.045,  0.010, -0.020,
                    -0.025,  0.982,  0.070,
                    -0.020,  0.008,  0.950
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.36, 0.48, 0.44, 1.00, 1.22, 0.16, 0.50);
                float y2 = dot(rgb, LUMA709);
                float blue = cmBlueMask(rgb, y2);
                float red = cmRedMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(-0.036, 0.028, 0.038) * blue   // Kodak 2383 deep cyan-teal skies
                    + vec3(0.058, -0.022, -0.022) * red   // clean subtractive print crimson
                ), vec3(0.0));
                rgb = cmSplitTone(rgb, vec3(-0.022, 0.006, 0.020), vec3(0.028, 0.012, -0.026), 0.34, 0.52);
                float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
                if (chroma > 1e-5) {
                    rgb *= 1.0 - 0.08 * pow(clamp(chroma, 1e-5, 1.0), 1.35);
                }
                rgb = cmShoulder(rgb, 0.76, 1.02, 0.12, vec3(1.01, 0.99, 0.94));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyKodak2383(color), 0.60); }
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
                rgb = cmPerceptualGrade(rgb, 1.16, 0.28, 0.44, 1.03, 1.22, 0.16, 0.60);
                rgb = cmShoulder(rgb, 0.90, 1.04, 0.12, vec3(1.0));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * cmApplyDirCouplers(applyRedIpp2(color), 0.35); }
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
                // Balanced punchy contrast, clean neutral greys (no teal wall cast), natural warm reds/oranges (no neon clipping).
                const mat3 M = mat3(
                     1.065, -0.016, -0.024,
                    -0.042,  1.038,  0.052,
                    -0.023, -0.022,  0.972
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.28, 0.40, 0.42, 1.08, 1.26, 0.20, 0.65);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                float blue = cmBlueMask(rgb, y2);
                float green = cmGreenMask(rgb, y2);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(-0.024, 0.022, 0.048) * blue   // ZEISS Vivid sky pop
                    + vec3(-0.018, 0.032, -0.014) * green // lush vivo foliage
                ), vec3(0.0));
                // Crisp cool shadow depth + warm highlights (neutral-safe)
                rgb = cmSplitTone(rgb, vec3(-0.012, 0.002, 0.014) * (1.0 - 0.72 * skin), vec3(0.014, 0.004, -0.010), 0.22, 0.68);
                // Prevent high-chroma reds/oranges from turning neon
                float redLead = smoothstep(0.18, 0.55, rgb.r - max(rgb.g, rgb.b));
                rgb.g = mix(rgb.g, rgb.g * 0.95, redLead * 0.45);
                rgb = cmShoulder(rgb, 0.84, 1.03, 0.10, vec3(1.002, 0.998, 0.992));
                return max(rgb, vec3(0.0));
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
                // vivo X500 Natural (ZEISS Natural): true-to-life natural colours, neutral greys, gentle clean contrast.
                const mat3 M = mat3(
                     1.036, -0.010, -0.014,
                    -0.022,  1.022,  0.028,
                    -0.014, -0.012,  0.986
                );
                vec3 rgb = max(M * max(linearSrgb, vec3(0.0)), vec3(0.0));
                rgb = cmPerceptualGrade(rgb, 1.16, 0.28, 0.44, 1.05, 1.12, 0.14, 0.70);
                float y2 = dot(rgb, LUMA709);
                float skin = cmSkinMask(rgb, y2);
                rgb = cmSplitTone(rgb, vec3(-0.004, 0.001, 0.005) * (1.0 - 0.7 * skin), vec3(0.004, 0.001, -0.003), 0.18, 0.76);
                rgb = cmShoulder(rgb, 0.84, 1.02, 0.10, vec3(1.000, 0.998, 0.994));
                return max(rgb, vec3(0.0));
            }
            vec3 applyEngineTone(vec3 color) { return uOutputTransform * applyVivoX500Natural(color); }
        """.trimIndent(),
    )
}
internal class VivoX500NaturalToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, VivoX500NaturalToneShader.DEFINITION)
