package com.hinnka.mycamera.preview

/**
 * GLES 3.0 fragment shaders for zero-copy 60 fps viewfinder monitoring:
 * - Sobel edge Focus Peaking with configurable threshold and RGB color
 * - IRE False-Color / striped Zebra highlight & shadow clipping monitor
 */
object ProAssistGlShaders {
    const val FOCUS_PEAKING_FRAGMENT = """#version 300 es
precision mediump float;
uniform sampler2D uTexture;
uniform highp vec2 uTexelSize;
uniform mediump float uThreshold;
uniform mediump vec3 uPeakColor;
in highp vec2 vTexCoord;
out mediump vec4 fragColor;

mediump float luma(mediump vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    mediump float l  = luma(texture(uTexture, vTexCoord + vec2(-uTexelSize.x, 0.0)).rgb);
    mediump float r  = luma(texture(uTexture, vTexCoord + vec2( uTexelSize.x, 0.0)).rgb);
    mediump float u  = luma(texture(uTexture, vTexCoord + vec2(0.0, -uTexelSize.y)).rgb);
    mediump float d  = luma(texture(uTexture, vTexCoord + vec2(0.0,  uTexelSize.y)).rgb);
    mediump float mag = abs(r - l) + abs(d - u);
    if (mag >= uThreshold) {
        mediump float a = clamp((mag - uThreshold) * 6.0 + 0.65, 0.0, 1.0);
        fragColor = vec4(uPeakColor, a);
    } else {
        fragColor = vec4(0.0);
    }
}
"""

    const val IRE_MONITOR_FRAGMENT = """#version 300 es
precision mediump float;
uniform sampler2D uTexture;
uniform int uFalseColor;
uniform mediump float uZebraHigh;
uniform mediump float uZebraLow;
uniform mediump float uOpacity;
in highp vec2 vTexCoord;
out mediump vec4 fragColor;

mediump vec3 ireFalseColor(mediump float ire) {
    if (ire < 2.0)  return vec3(0.482, 0.173, 0.749);
    if (ire < 12.0) return vec3(0.114, 0.306, 0.847);
    if (ire < 45.0) return vec3(0.024, 0.714, 0.831);
    if (ire < 55.0) return vec3(0.133, 0.773, 0.369);
    if (ire < 72.0) return vec3(0.957, 0.447, 0.714);
    if (ire < 88.0) return vec3(0.980, 0.800, 0.082);
    if (ire < 97.0) return vec3(0.984, 0.573, 0.235);
    return vec3(0.937, 0.267, 0.267);
}

void main() {
    mediump vec3 c = texture(uTexture, vTexCoord).rgb;
    mediump float ire = clamp(dot(c, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0) * 100.0;
    if (uFalseColor == 1) {
        fragColor = vec4(ireFalseColor(ire), clamp(uOpacity, 0.1, 1.0));
    } else {
        highp float stripe = mod(floor(gl_FragCoord.x + gl_FragCoord.y) * 0.125, 2.0);
        if (ire >= uZebraHigh && stripe < 1.0) {
            fragColor = vec4(0.90, 0.22, 0.21, 0.80);
        } else if (ire <= uZebraLow && stripe < 1.0) {
            fragColor = vec4(0.12, 0.53, 0.90, 0.80);
        } else {
            fragColor = vec4(0.0);
        }
    }
}
"""
}
