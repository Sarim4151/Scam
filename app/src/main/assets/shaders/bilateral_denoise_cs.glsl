#version 310 es
// Edge-preserving 5x5 bilateral shadow denoise compute shader (GLES 3.1 / Vulkan-class GPUs).
// Smooths high-ISO chroma & luma noise in flat regions while protecting sharp text and edges.
layout(local_size_x = 16, local_size_y = 16, local_size_z = 1) in;

layout(rgba8, binding = 0) readonly uniform highp image2D uInput;
layout(rgba8, binding = 1) writeonly uniform highp image2D uOutput;

layout(location = 0) uniform float uSigmaSpatial;
layout(location = 1) uniform float uSigmaRange;

float luma709(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    ivec2 size = imageSize(uInput);
    ivec2 gid = ivec2(gl_GlobalInvocationID.xy);
    if (gid.x >= size.x || gid.y >= size.y) {
        return;
    }

    vec4 centerSample = imageLoad(uInput, gid);
    vec3 center = centerSample.rgb;
    float centerL = luma709(center);

    float inv2Spatial = 0.5 / max(uSigmaSpatial * uSigmaSpatial, 1e-4);
    float inv2Range = 0.5 / max(uSigmaRange * uSigmaRange, 1e-5);

    vec3 sum = vec3(0.0);
    float wSum = 0.0;

    for (int dy = -2; dy <= 2; ++dy) {
        for (int dx = -2; dx <= 2; ++dx) {
            ivec2 p = clamp(gid + ivec2(dx, dy), ivec2(0), size - ivec2(1));
            vec3 s = imageLoad(uInput, p).rgb;
            float dist2 = float(dx * dx + dy * dy);
            float dL = luma709(s) - centerL;
            float w = exp(-(dist2 * inv2Spatial + (dL * dL) * inv2Range));
            sum += s * w;
            wSum += w;
        }
    }

    vec3 outColor = (wSum > 1e-5) ? (sum / wSum) : center;
    imageStore(uOutput, gid, vec4(clamp(outColor, 0.0, 1.0), centerSample.a));
}
