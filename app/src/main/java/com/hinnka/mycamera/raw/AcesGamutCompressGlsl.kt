package com.hinnka.mycamera.raw

/**
 * ACES Reference Gamut Compression (RGC) in GLSL.
 * Based on Jed Smith's `jedypod/gamut-compress` and ASWF `aces-vwg-gamut-mapping-2020` (Apache-2.0).
 *
 * Smoothly pulls extreme narrow-band out-of-gamut colors (LEDs, lasers, stage lights, saturated
 * sunsets) back inside the working gamut along the achromatic axis `max(r, g, b)` without altering
 * in-gamut midtones or skin tones.
 */
internal object AcesGamutCompressGlsl {
    val GLSL_FUNCTIONS = """
        float acesRgcCompress(float dist, float lim, float thr, float pwr) {
            if (dist <= thr) return dist;
            float base = max(pow(max((1.0 - thr) / max(lim - thr, 1e-6), 1e-6), -pwr) - 1.0, 1e-6);
            float s = (lim - thr) / pow(base, 1.0 / pwr);
            float nd = max((dist - thr) / max(s, 1e-6), 1e-6);
            float p = pow(nd, pwr);
            return thr + s * nd / pow(1.0 + p, 1.0 / pwr);
        }

        vec3 applyAcesGamutCompress(vec3 rgb) {
            float ach = max(rgb.r, max(rgb.g, rgb.b));
            if (ach <= 1e-6) return max(rgb, vec3(0.0));
            vec3 d = (ach - rgb) / abs(ach);
            // Official ACES RGC thresholds/limits (smooth compression starting past ~80% saturation)
            const vec3 thr = vec3(0.815, 0.803, 0.880);
            const vec3 lim = vec3(1.147, 1.264, 1.312);
            const float pwr = 1.2;
            vec3 cd = vec3(
                acesRgcCompress(d.r, lim.r, thr.r, pwr),
                acesRgcCompress(d.g, lim.g, thr.g, pwr),
                acesRgcCompress(d.b, lim.b, thr.b, pwr)
            );
            return max(ach - cd * abs(ach), vec3(0.0));
        }
    """.trimIndent()
}
