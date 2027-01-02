package com.hinnka.mycamera.lut

import android.opengl.GLES30
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Unified 6-stage GLES ES 3.00 Color Science pipeline (zero extra FBO passes or samplers):
 *  1. ACES 1.3 Reference Gamut Compression (RGC) — cures narrow-band LED/neon clipping
 *  2. CIE CAT16 Chromatic Adaptation — accurate mixed/tungsten white balance
 *  3. Dual-Illuminant Per-Lens CCM Matching — seamless UW / Main / Tele continuity
 *  4. Equitable Skin-Tone Line Anchor (Fitzpatrick I–VI) — Oklab vector + shadow protection
 *  5. Hue-Preserving Highlight Roll-Off — eliminates sunset/skin highlight skew
 *  6. Film Print Emulation (FPE) 3×3 Dye Crosstalk Matrix — organic warm-roll / dense shadows
 */
data class ColorScienceParams(
    val panelOpen: Boolean = false,
    val acesRgcEnabled: Boolean = true,
    val cat16Strength: Float = 0.0f,        // 0..1
    val cat16WarmthShift: Float = 0.0f,     // -1 (cool/shade) .. +1 (warm/tungsten)
    val lensMatchEnabled: Boolean = true,
    val skinAnchorStrength: Float = 0.40f,  // 0..1
    val highlightRollOff: Float = 0.35f,    // 0..1
    val fpeDyeStrength: Float = 0.0f,       // 0..1
) {
    val isAnyActive: Boolean
        get() = acesRgcEnabled ||
            cat16Strength > 0.005f ||
            lensMatchEnabled ||
            skinAnchorStrength > 0.005f ||
            highlightRollOff > 0.005f ||
            fpeDyeStrength > 0.005f
}

object ColorScienceStore {
    private val _state = MutableStateFlow(ColorScienceParams())
    val state: StateFlow<ColorScienceParams> = _state.asStateFlow()

    /** 0 = Main (~24–30mm), 1 = Ultra-Wide (<20mm), 2 = Tele (>45mm). */
    @Volatile
    var activeLensSlot: Int = 0

    fun update(transform: (ColorScienceParams) -> ColorScienceParams) {
        _state.update(transform)
    }

    fun reset() {
        _state.update { ColorScienceParams(panelOpen = it.panelOpen) }
    }
}

object ColorSciencePipelineShader {
    val GLSL_UNIFORMS = """
        uniform float uSciAcesRgc;
        uniform float uSciCat16;
        uniform float uSciCat16Warmth;
        uniform float uSciLensMatch;
        uniform int uSciLensSlot;
        uniform float uSciSkinAnchor;
        uniform float uSciHighlightRoll;
        uniform float uSciFpeDye;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        float sciWrapHue(float a, float b) {
            float d = a - b;
            if (d > 3.14159265) d -= 6.28318530;
            if (d < -3.14159265) d += 6.28318530;
            return d;
        }

        // 1. ACES 1.3 Reference Gamut Compression (soft parabolic pull above neutral distance threshold)
        vec3 sciAcesRgc(vec3 c) {
            float ach = max(c.r, max(c.g, c.b));
            if (ach <= 1e-5) return max(c, vec3(0.0));
            vec3 d = (ach - c) / ach;
            vec3 thr = vec3(0.815, 0.803, 0.880);
            vec3 lim = vec3(1.147, 1.264, 1.312);
            vec3 cd;
            for (int i = 0; i < 3; i++) {
                float di = d[i];
                float ti = thr[i];
                float li = lim[i];
                if (di <= ti) {
                    cd[i] = di;
                } else {
                    float s = (li - ti) / pow(max(pow(max(1.0 - ti, 1e-5), -1.2) - 1.0, 1e-5), 0.8333333);
                    float nd = (di - ti) / max(s, 1e-5);
                    cd[i] = ti + s * nd / pow(max(1.0 + pow(max(nd, 0.0), 1.2), 1e-5), 0.8333333);
                }
            }
            return max(ach - cd * ach, vec3(0.0));
        }

        // 2. CIE CAT16 Chromatic Adaptation (sRGB linear <-> XYZ <-> CAT16 LMS)
        vec3 sciCat16Adapt(vec3 rgb, float warmth, float amt) {
            vec3 xyz = vec3(
                0.4124564 * rgb.r + 0.3575761 * rgb.g + 0.1804375 * rgb.b,
                0.2126729 * rgb.r + 0.7151522 * rgb.g + 0.0721750 * rgb.b,
                0.0193339 * rgb.r + 0.1191920 * rgb.g + 0.9503041 * rgb.b
            );
            vec3 lms = vec3(
                 0.401288 * xyz.x + 0.650173 * xyz.y - 0.051461 * xyz.z,
                -0.250268 * xyz.x + 1.204414 * xyz.y + 0.045854 * xyz.z,
                -0.002079 * xyz.x + 0.048952 * xyz.y + 0.953127 * xyz.z
            );
            float gainL = 1.0 + warmth * 0.16 * amt;
            float gainM = 1.0 + warmth * 0.02 * amt;
            float gainS = 1.0 - warmth * 0.22 * amt;
            lms *= vec3(gainL, gainM, gainS);
            vec3 xyzA = vec3(
                 1.86206786 * lms.x - 1.01125463 * lms.y + 0.14918677 * lms.z,
                 0.38752654 * lms.x + 0.62144744 * lms.y - 0.00897398 * lms.z,
                -0.01584150 * lms.x - 0.03412294 * lms.y + 1.04996444 * lms.z
            );
            return max(vec3(
                 3.2404542 * xyzA.x - 1.5371385 * xyzA.y - 0.4985314 * xyzA.z,
                -0.9692660 * xyzA.x + 1.8760108 * xyzA.y + 0.0415560 * xyzA.z,
                 0.0556434 * xyzA.x - 0.2040259 * xyzA.y + 1.0572252 * xyzA.z
            ), vec3(0.0));
        }

        // 3. Dual-Illuminant Per-Lens CCM Match (UW / Main / Tele micro-normalization)
        vec3 sciLensCcmMatch(vec3 c, int slot) {
            if (slot == 1) {
                // Ultra-Wide: counteract slight cool-green cast common on small UW sensors
                return max(vec3(
                    1.022 * c.r - 0.010 * c.g - 0.004 * c.b,
                   -0.006 * c.r + 0.992 * c.g + 0.006 * c.b,
                   -0.004 * c.r - 0.008 * c.g + 1.014 * c.b
                ), vec3(0.0));
            }
            if (slot == 2) {
                // Telephoto: preserve neutral warmth & crisp blue separation
                return max(vec3(
                    1.010 * c.r - 0.004 * c.g - 0.002 * c.b,
                   -0.004 * c.r + 1.002 * c.g + 0.002 * c.b,
                    0.000 * c.r - 0.004 * c.g + 1.008 * c.b
                ), vec3(0.0));
            }
            return c;
        }

        // 4. Equitable Skin-Tone Line Anchor (Fitzpatrick I–VI in Oklab)
        vec3 sciSkinAnchor(vec3 c, float amt) {
            float lLin = 0.41216561 * c.r + 0.53627521 * c.g + 0.05145757 * c.b;
            float mLin = 0.21185911 * c.r + 0.68071896 * c.g + 0.10740658 * c.b;
            float sLin = 0.08830979 * c.r + 0.28184787 * c.g + 0.63026136 * c.b;
            float lp = pow(max(lLin, 1e-6), 0.33333333);
            float mp = pow(max(mLin, 1e-6), 0.33333333);
            float sp = pow(max(sLin, 1e-6), 0.33333333);
            float oL = 0.21045426 * lp + 0.79361779 * mp - 0.00407205 * sp;
            float oa = 1.97799850 * lp - 2.42859221 * mp + 0.45059371 * sp;
            float ob = 0.02590404 * lp + 0.78277177 * mp - 0.80867577 * sp;
            float C = sqrt(max(oa * oa + ob * ob, 0.0));
            if (C < 0.015 || C > 0.24) return c;
            float h = atan(ob, oa);
            float targetH = 0.88; // ~50° natural memory-color skin line
            float wHue = 1.0 - smoothstep(0.14, 0.48, abs(sciWrapHue(h, targetH)));
            float wChroma = smoothstep(0.018, 0.045, C) * (1.0 - smoothstep(0.16, 0.24, C));
            float w = wHue * wChroma * amt;
            if (w <= 0.001) return c;
            // Pull cast gently toward natural skin vector + lift crushed deep-skin shadows
            h += sciWrapHue(targetH, h) * 0.22 * w;
            float darkLift = (1.0 - smoothstep(0.12, 0.46, oL)) * 0.038 * w;
            oL = min(oL + darkLift, 0.99);
            float na = C * cos(h);
            float nb = C * sin(h);
            float l3 = oL + 0.39633778 * na + 0.21580376 * nb;
            float m3 = oL - 0.10556135 * na - 0.06385417 * nb;
            float s3 = oL - 0.08948418 * na - 1.29148555 * nb;
            return max(vec3(
                 4.07674166 * (l3*l3*l3) - 3.30771159 * (m3*m3*m3) + 0.23096993 * (s3*s3*s3),
                -1.26843800 * (l3*l3*l3) + 2.60975740 * (m3*m3*m3) - 0.34131940 * (s3*s3*s3),
                -0.00419609 * (l3*l3*l3) - 0.70341861 * (m3*m3*m3) + 1.70761470 * (s3*s3*s3)
            ), vec3(0.0));
        }

        // 5. Hue-Preserving Highlight Roll-Off (constant-hue knee compression)
        vec3 sciHighlightRollOff(vec3 c, float amt) {
            float y = dot(c, vec3(0.2126, 0.7152, 0.0722));
            float knee = 0.72;
            if (y <= knee) return c;
            float excess = y - knee;
            float yComp = knee + (1.0 - knee) * (1.0 - exp(-excess / max(0.32 - 0.12 * amt, 0.12)));
            float scale = yComp / max(y, 1e-5);
            vec3 rolled = c * scale;
            float whiteDesat = smoothstep(0.84, 1.35, y) * 0.28 * amt;
            return max(mix(rolled, vec3(yComp), whiteDesat), vec3(0.0));
        }

        // 6. Film Print Emulation (FPE) 3×3 Subtractive Dye Crosstalk + Soft Log Shoulder
        vec3 sciFpeDyeMatrix(vec3 c, float amt) {
            vec3 dye = max(vec3(
                1.045 * c.r - 0.025 * c.g - 0.015 * c.b,
                0.018 * c.r + 0.992 * c.g - 0.012 * c.b,
               -0.020 * c.r + 0.035 * c.g + 0.965 * c.b
            ), vec3(0.0));
            // Subtle warm highlight roll + cool dense shadow split typical of Kodak 2383 print stock
            float y = clamp(dot(dye, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
            float shadowCool = (1.0 - smoothstep(0.0, 0.28, y)) * 0.012;
            float hlWarm = smoothstep(0.65, 1.0, y) * 0.015;
            dye += vec3(hlWarm - shadowCool * 0.4, hlWarm * 0.3, shadowCool - hlWarm * 0.5);
            return max(mix(c, dye, amt), vec3(0.0));
        }

        vec3 applyColorSciencePipelineLinear(vec3 linearRgb) {
            vec3 c = max(linearRgb, vec3(0.0));
            if (uSciAcesRgc > 0.5) c = sciAcesRgc(c);
            if (uSciCat16 > 0.005) c = sciCat16Adapt(c, uSciCat16Warmth, uSciCat16);
            if (uSciLensMatch > 0.5) c = sciLensCcmMatch(c, uSciLensSlot);
            if (uSciSkinAnchor > 0.005) c = sciSkinAnchor(c, uSciSkinAnchor);
            if (uSciHighlightRoll > 0.005) c = sciHighlightRollOff(c, uSciHighlightRoll);
            if (uSciFpeDye > 0.005) c = sciFpeDyeMatrix(c, uSciFpeDye);
            return max(c, vec3(0.0));
        }
    """.trimIndent()

    fun bind(program: Int, p: ColorScienceParams, lensSlot: Int = ColorScienceStore.activeLensSlot) {
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciAcesRgc"), if (p.acesRgcEnabled) 1f else 0f)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciCat16"), p.cat16Strength.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciCat16Warmth"), p.cat16WarmthShift.coerceIn(-1f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciLensMatch"), if (p.lensMatchEnabled) 1f else 0f)
        GLES30.glUniform1i(GlUniformCache.loc(program, "uSciLensSlot"), lensSlot)
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciSkinAnchor"), p.skinAnchorStrength.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciHighlightRoll"), p.highlightRollOff.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uSciFpeDye"), p.fpeDyeStrength.coerceIn(0f, 1f))
    }
}
