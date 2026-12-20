package com.hinnka.mycamera.raw

/**
 * Darktable / RawTherapee-style "inpaint opposed" Bayer/linear highlight reconstruction.
 * Runs in linear working space strictly before tone mapping and uOutputTransform,
 * restoring natural chroma and rolloff instead of flat clipping or magenta highlights.
 */
internal object HighlightReconstructionPass {
    val GLSL_FUNCTIONS = """
        vec3 reconstructHighlightsOpposed(
            sampler2D tex,
            vec2 uv,
            vec2 texelSize,
            vec3 rgb,
            float clipLevel
        ) {
            float maxC = max(rgb.r, max(rgb.g, rgb.b));
            if (maxC < clipLevel * 0.92) return rgb;

            // Sample 4-neighborhood to estimate unclipped opposed chrominance ratio
            vec3 n0 = texture(tex, uv + vec2(texelSize.x, 0.0)).rgb;
            vec3 n1 = texture(tex, uv - vec2(texelSize.x, 0.0)).rgb;
            vec3 n2 = texture(tex, uv + vec2(0.0, texelSize.y)).rgb;
            vec3 n3 = texture(tex, uv - vec2(0.0, texelSize.y)).rgb;
            vec3 avgN = (n0 + n1 + n2 + n3) * 0.25;

            bvec3 clipped = greaterThanEqual(rgb, vec3(clipLevel));
            int clipCount = int(clipped.r) + int(clipped.g) + int(clipped.b);
            if (clipCount == 0 || clipCount == 3) {
                // Softly desaturate near full 3-channel clip to prevent magenta/cyan cast
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float t = smoothstep(clipLevel * 0.92, clipLevel * 1.15, maxC);
                return mix(rgb, vec3(luma), t * 0.65);
            }

            // Opposed chroma recovery: shift clipped channel(s) using unclipped channel anchor
            float anchor = dot(rgb * vec3(not(clipped)), vec3(1.0)) / float(3 - clipCount);
            float avgAnchor = dot(avgN * vec3(not(clipped)), vec3(1.0)) / float(3 - clipCount);
            vec3 chromaOffset = avgN - vec3(avgAnchor);
            vec3 recovered = vec3(
                clipped.r ? max(rgb.r, anchor + chromaOffset.r) : rgb.r,
                clipped.g ? max(rgb.g, anchor + chromaOffset.g) : rgb.g,
                clipped.b ? max(rgb.b, anchor + chromaOffset.b) : rgb.b
            );
            float blend = smoothstep(clipLevel * 0.92, clipLevel, maxC);
            return mix(rgb, max(recovered, rgb), blend);
        }
    """.trimIndent()
}
