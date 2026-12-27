package com.hinnka.mycamera.lut

/**
 * GLES 3.0 shader helpers adding Dinesh-parity Studio Lighting capabilities:
 * - Independent background light & backdrop styles (`NATURAL`, `GRADIENT_DARK`, `SEAMLESS_WHITE`,
 *   `SEAMLESS_GREY`, `COLOR_GEL`) with zero impact on subject skin/edges.
 * - Tracked 3D reflector region lock anchoring virtual reflector falloff onto a moving subject box.
 * All math is guarded against NaN / divide-by-zero and tuned with `mediump` for Mali/Adreno FP16.
 */
object StudioBackgroundLightGlsl {
    const val FUNCTIONS_GLSL = """
// Background style: 0=natural, 1=gradient_dark, 2=seamless_white, 3=seamless_grey, 4=color_gel
mediump vec3 studioBackgroundLight(
    mediump vec3 color,
    highp vec2 uv,
    mediump float subjectMask,
    int bgStyle,
    mediump vec3 bgColor,
    mediump float bgStrength,
    mediump float bgDim
) {
    mediump float bgWeight = clamp(1.0 - subjectMask, 0.0, 1.0);
    if (bgWeight <= 0.001) return color;
    mediump float dist = length((uv - vec2(0.5)) * vec2(1.0, 1.15));
    mediump float vignette = clamp(1.0 - dist * dist * 1.15, 0.0, 1.0);
    mediump vec3 target = color * (1.0 - clamp(bgDim, 0.0, 0.85));
    if (bgStyle == 1) {
        target = mix(color * 0.12, target + bgColor * bgStrength * 0.35, vignette);
    } else if (bgStyle == 2) {
        target = mix(target, vec3(0.92, 0.92, 0.94), clamp(bgStrength, 0.0, 0.85));
    } else if (bgStyle == 3) {
        target = mix(target, vec3(0.45, 0.45, 0.47), clamp(bgStrength, 0.0, 0.85));
    } else if (bgStyle == 4) {
        target = target + bgColor * (bgStrength * (0.25 + 0.75 * vignette));
    } else {
        target = target + bgColor * (bgStrength * 0.25 * vignette);
    }
    return mix(color, max(target, vec3(0.0)), bgWeight);
}

// Tracked reflector region: region = vec4(centerX, centerY, halfWidth, halfHeight)
mediump float applyTrackedReflectorRegion(
    highp vec2 uv,
    highp vec4 region,
    mediump float softness
) {
    highp vec2 safeHalf = max(region.zw, vec2(0.05));
    highp vec2 d = abs(uv - region.xy) / safeHalf;
    mediump float normDist = length(d);
    mediump float feather = max(softness, 0.05);
    return clamp(1.0 - smoothstep(1.0 - feather, 1.0 + feather, normDist), 0.0, 1.0);
}
"""
}
