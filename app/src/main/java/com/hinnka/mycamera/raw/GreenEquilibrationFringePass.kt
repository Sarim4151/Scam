package com.hinnka.mycamera.raw

/**
 * Pure-math ISP stage for:
 * 1) Subtle Bayer green-channel equilibration (prevents fine maze artifacts)
 * 2) Edge-aware purple/cyan axial chromatic-aberration fringe suppression along high-contrast edges.
 */
internal object GreenEquilibrationFringePass {
    val GLSL_FUNCTIONS = """
        vec3 equilibrateGreenAndSuppressFringe(
            sampler2D tex,
            vec2 uv,
            vec2 texelSize,
            vec3 linearRgb
        ) {
            vec3 n = texture(tex, uv + vec2(0.0, -texelSize.y)).rgb;
            vec3 s = texture(tex, uv + vec2(0.0,  texelSize.y)).rgb;
            vec3 e = texture(tex, uv + vec2( texelSize.x, 0.0)).rgb;
            vec3 w = texture(tex, uv + vec2(-texelSize.x, 0.0)).rgb;

            // 1. Subtle green-channel equilibration across 4-neighborhood
            float avgG = (n.g + s.g + e.g + w.g) * 0.25;
            float gDiff = abs(linearRgb.g - avgG);
            float eqWeight = (1.0 - smoothstep(0.02, 0.14, gDiff)) * 0.25;
            vec3 rgb = vec3(linearRgb.r, mix(linearRgb.g, avgG, eqWeight), linearRgb.b);

            // 2. Edge-aware purple/cyan axial CA desaturation at high-contrast edges
            float lumaCenter = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            float edgeContrast = max(
                max(abs(dot(n, vec3(0.2126, 0.7152, 0.0722)) - lumaCenter),
                    abs(dot(s, vec3(0.2126, 0.7152, 0.0722)) - lumaCenter)),
                max(abs(dot(e, vec3(0.2126, 0.7152, 0.0722)) - lumaCenter),
                    abs(dot(w, vec3(0.2126, 0.7152, 0.0722)) - lumaCenter))
            );
            float edgeMask = smoothstep(0.08, 0.35, edgeContrast);

            // Purple/magenta fringe: high R & B relative to G
            float purpleExcess = max(min(rgb.r, rgb.b) - rgb.g, 0.0);
            // Cyan fringe: high G & B relative to R
            float cyanExcess = max(min(rgb.g, rgb.b) - rgb.r, 0.0);
            float fringeMask = clamp((purpleExcess + cyanExcess) * 3.5, 0.0, 1.0) * edgeMask;
            return mix(rgb, vec3(lumaCenter), fringeMask * 0.65);
        }
    """.trimIndent()
}
