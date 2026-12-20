package com.hinnka.mycamera.raw

/** Final SDR delivery only. Keep signed engine output until this boundary; never use for RAW/log/HDR. */
internal object RawDisplayGamut {
    val GLSL = """
        vec3 fitDisplaySrgb(vec3 color) {
            if (any(isnan(color)) || any(isinf(color))) return vec3(0.0);
            // Already representable colors, including neutral grey, are exactly unchanged.
            if (all(greaterThanEqual(color, vec3(0.0))) &&
                all(lessThanEqual(color, vec3(1.0)))) return color;
            float y = clamp(dot(color, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
            vec3 chroma = color - vec3(y);
            float scale = 1.0;
            for (int i = 0; i < 3; ++i) {
                if (chroma[i] > 0.0) scale = min(scale, (1.0 - y) / chroma[i]);
                if (chroma[i] < 0.0) scale = min(scale, -y / chroma[i]);
            }
            // One chroma scale preserves the linear-RGB hue direction and luminance;
            // separate channel clipping changes both when a calibrated matrix leaves sRGB.
            return clamp(vec3(y) + clamp(scale, 0.0, 1.0) * chroma, 0.0, 1.0);
        }
    """.trimIndent()
}
