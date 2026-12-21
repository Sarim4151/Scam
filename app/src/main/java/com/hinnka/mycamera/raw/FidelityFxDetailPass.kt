package com.hinnka.mycamera.raw

/**
 * AMD FidelityFX Contrast Adaptive Sharpening (CAS) and Robust CAS (RCAS) in pure GLSL.
 * Reference: GPUOpen-Effects/FidelityFX-CAS (MIT License).
 *
 * Adapts sharpening strength per-pixel to local contrast so soft areas gain crisp optical
 * micro-detail while already-sharp edges and high-ISO noise are automatically backed off
 * (zero ringing halos, zero grain amplification). Identity bypass when `sharpness <= 0.001`.
 */
object FidelityFxDetailPass {
    val GLSL_FUNCTIONS = """
        vec3 applyFidelityFxCas(sampler2D tex, vec2 uv, vec2 texelSize, float sharpness) {
            vec3 e = texture(tex, uv).rgb;
            float s = clamp(sharpness, 0.0, 1.0);
            if (s <= 0.001) return e;

            vec3 b = texture(tex, uv + vec2( 0.0, -texelSize.y)).rgb;
            vec3 d = texture(tex, uv + vec2(-texelSize.x,  0.0)).rgb;
            vec3 f = texture(tex, uv + vec2( texelSize.x,  0.0)).rgb;
            vec3 h = texture(tex, uv + vec2( 0.0,  texelSize.y)).rgb;

            // Cross min/max bounds for anti-ringing
            vec3 mn = min(min(min(d, e), min(f, b)), h);
            vec3 mx = max(max(max(d, e), max(f, b)), h);

            // Distance to clipping limits determines safe local sharpening headroom
            vec3 amp = clamp(min(mn, 1.0 - mx) / max(mx, vec3(1e-5)), 0.0, 1.0);
            amp = sqrt(amp);

            // CAS peak lobe weight mapped from [0, 1] sharpness -> [-1/8, -1/5]
            float peak = -1.0 / mix(8.0, 5.0, s);
            vec3 w = amp * peak;
            vec3 rcpW = 1.0 / max(1.0 + 4.0 * w, vec3(1e-5));

            vec3 sharpened = ((b + d + f + h) * w + e) * rcpW;
            return clamp(sharpened, mn, mx);
        }

        vec3 applyFidelityFxRcas(vec3 center, vec3 top, vec3 left, vec3 right, vec3 bottom, float sharpness) {
            float s = clamp(sharpness, 0.0, 1.0);
            if (s <= 0.001) return center;

            float lumaC = dot(center, vec3(0.2126, 0.7152, 0.0722));
            float lumaT = dot(top,    vec3(0.2126, 0.7152, 0.0722));
            float lumaL = dot(left,   vec3(0.2126, 0.7152, 0.0722));
            float lumaR = dot(right,  vec3(0.2126, 0.7152, 0.0722));
            float lumaB = dot(bottom, vec3(0.2126, 0.7152, 0.0722));

            float mnL = min(min(min(lumaT, lumaL), min(lumaR, lumaB)), lumaC);
            float mxL = max(max(max(lumaT, lumaL), max(lumaR, lumaB)), lumaC);

            // Noise limiter reduces RCAS weight on high-frequency flat-noise spikes
            float nz = clamp(0.25 * (lumaT + lumaL + lumaR + lumaB) - lumaC, -1.0, 1.0);
            float noiseScale = 1.0 - 0.5 * clamp(abs(nz) / max(mxL - mnL, 1e-4), 0.0, 1.0);

            float hitMin = mnL / max(4.0 * mxL, 1e-5);
            // Denominator (4*mnL - 4) is always <= 0 for mnL in [0, 1]; clamp away from 0 with min(), not max().
            float hitMax = (1.0 - mxL) / min(4.0 * mnL - 4.0, -1e-5);
            float lobe = max(-hitMin, hitMax);
            float w = max(-0.1875, min(lobe, 0.0)) * s * noiseScale;

            vec3 outRgb = (w * (top + left + right + bottom) + center) / max(4.0 * w + 1.0, 1e-5);
            return clamp(outRgb, min(min(top, left), min(right, min(bottom, center))), max(max(top, left), max(right, max(bottom, center))));
        }
    """.trimIndent()
}
