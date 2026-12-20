package com.hinnka.mycamera.raw

/**
 * Halo-free edge-aware Guided / Bilateral Local Tone Mapping in linear working space.
 * Runs strictly before the selected RawRenderingEngine tone curve and uOutputTransform,
 * keeping shadows clean and high-contrast skylines halo-free.
 */
internal object GuidedFilterLtmPass {
    val GLSL_FUNCTIONS = """
        vec3 applyGuidedLinearLtm(
            sampler2D tex,
            vec2 uv,
            vec2 texelSize,
            vec3 linearRgb,
            float strength
        ) {
            if (strength <= 0.001) return linearRgb;
            float y = max(dot(linearRgb, vec3(0.2126, 0.7152, 0.0722)), 1e-5);
            float logY = log2(y);

            // Edge-aware bilateral base luminance estimation (sigma_r = 0.65 EV)
            float sumW = 1.0;
            float sumLogY = logY;
            const float invTwoSigma2 = 1.0 / (2.0 * 0.65 * 0.65);
            vec2 offsets[4] = vec2[4](
                vec2( 2.0,  0.0),
                vec2(-2.0,  0.0),
                vec2( 0.0,  2.0),
                vec2( 0.0, -2.0)
            );
            for (int i = 0; i < 4; i++) {
                vec3 sRgb = max(texture(tex, uv + offsets[i] * texelSize).rgb, vec3(0.0));
                float sy = max(dot(sRgb, vec3(0.2126, 0.7152, 0.0722)), 1e-5);
                float sLogY = log2(sy);
                float d = sLogY - logY;
                float w = exp(-(d * d) * invTwoSigma2);
                sumW += w;
                sumLogY += w * sLogY;
            }
            float baseLogY = sumLogY / sumW;
            float detailLog = logY - baseLogY;

            // Gentle highlight-only compression above -1.0 EV so deep shadows and true blacks
            // are NEVER lifted into milky grey haze.
            float s = clamp(strength, 0.0, 1.0);
            float highExcess = max(baseLogY + 1.0, 0.0);
            float compressedBase = baseLogY - highExcess * (0.22 * s);
            float outY = exp2(compressedBase + detailLog * (1.0 + 0.08 * s));
            return max(linearRgb * (outY / y), vec3(0.0));
        }
    """.trimIndent()
}
