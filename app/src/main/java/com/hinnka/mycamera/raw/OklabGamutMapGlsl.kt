package com.hinnka.mycamera.raw

/**
 * Björn Ottosson's Oklab / OkLCh forward & inverse transforms plus fast CSS Color 4
 * perceptual gamut mapping (hue- and lightness-preserving chroma compression) in GLSL.
 */
internal object OklabGamutMapGlsl {
    val GLSL_FUNCTIONS = """
        float okCbrt(float x) {
            float ax = abs(x);
            if (ax < 1e-7) return 0.0;
            return sign(x) * pow(ax, 1.0 / 3.0);
        }

        vec3 linearRec2020ToOklab(vec3 c) {
            // Rec.2020 linear -> LMS (via XYZ D65 exact transform)
            float l = 0.6167596970 * c.r + 0.3601880240 * c.g + 0.0230522790 * c.b;
            float m = 0.2651316740 * c.r + 0.6358515800 * c.g + 0.0990167460 * c.b;
            float s = 0.1001279150 * c.r + 0.2038783840 * c.g + 0.6959937010 * c.b;
            float l_ = okCbrt(l);
            float m_ = okCbrt(m);
            float s_ = okCbrt(s);
            return vec3(
                0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_,
                1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_,
                0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_
            );
        }

        vec3 oklabToLinearRec2020(vec3 lab) {
            float l_ = lab.x + 0.3963377774 * lab.y + 0.2158037573 * lab.z;
            float m_ = lab.x - 0.1055613458 * lab.y - 0.0638541728 * lab.z;
            float s_ = lab.x - 0.0894841775 * lab.y - 1.2914855480 * lab.z;
            float l = l_ * l_ * l_;
            float m = m_ * m_ * m_;
            float s = s_ * s_ * s_;
            return vec3(
                 1.6604910021 * l - 0.9032842619 * m + 0.2427932598 * s,
                -0.6305196215 * l + 1.8152928588 * m - 0.1847732373 * s,
                 0.0033822199 * l - 0.3911191294 * m + 1.3877369095 * s
            );
        }

        bool inUnitGamut(vec3 c) {
            return c.r >= 0.0 && c.r <= 1.0 && c.g >= 0.0 && c.g <= 1.0 && c.b >= 0.0 && c.b <= 1.0;
        }

        /**
         * Fast 6-step CSS Color 4 binary-search OkLCh gamut mapper in linear Rec.2020.
         * Keeps lightness (L) and perceptual hue (h) locked when pulling out-of-gamut pixels inside [0, 1].
         */
        vec3 gamutMapOklchRec2020(vec3 rec2020) {
            if (inUnitGamut(rec2020)) return rec2020;
            vec3 lab = linearRec2020ToOklab(max(rec2020, vec3(0.0)));
            if (lab.x >= 0.999) return vec3(1.0);
            if (lab.x <= 0.001) return vec3(0.0);
            float lo = 0.0;
            float hi = 1.0;
            vec3 best = vec3(lab.x);
            for (int i = 0; i < 6; i++) {
                float mid = 0.5 * (lo + hi);
                vec3 cand = oklabToLinearRec2020(vec3(lab.x, lab.y * mid, lab.z * mid));
                if (inUnitGamut(cand)) {
                    best = cand;
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            return clamp(best, 0.0, 1.0);
        }
    """.trimIndent()
}
