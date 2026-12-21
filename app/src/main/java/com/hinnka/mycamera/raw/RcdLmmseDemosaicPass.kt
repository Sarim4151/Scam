package com.hinnka.mycamera.raw

enum class DemosaicAlgorithmMode(val id: Int, val label: String) {
    AUTO(0, "Auto (RCD/LMMSE)"),
    RCD(1, "RCD"),
    LMMSE(2, "LMMSE"),
    ;

    companion object {
        fun resolveForIso(mode: DemosaicAlgorithmMode, iso: Int): DemosaicAlgorithmMode = when (mode) {
            AUTO -> if (iso >= 800) LMMSE else RCD
            else -> mode
        }
    }
}

/**
 * GLSL ES 3.0 Ratio Corrected Demosaicing (RCD, crisp daylight diagonals) and
 * Linear Minimum Mean Square Error (LMMSE, noise-free high-ISO shadows) helpers.
 */
object RcdLmmseDemosaicPass {
    val GLSL_FUNCTIONS = """
        // RCD-inspired directional green & chroma-ratio interpolation
        vec3 demosaicRcdSample(sampler2D bayerTex, vec2 uv, vec2 texelSize, int cfaPattern) {
            float c = texture(bayerTex, uv).r;
            float n1 = texture(bayerTex, uv + vec2(0.0, -texelSize.y)).r;
            float s1 = texture(bayerTex, uv + vec2(0.0,  texelSize.y)).r;
            float e1 = texture(bayerTex, uv + vec2( texelSize.x, 0.0)).r;
            float w1 = texture(bayerTex, uv + vec2(-texelSize.x, 0.0)).r;
            float n2 = texture(bayerTex, uv + vec2(0.0, -2.0 * texelSize.y)).r;
            float s2 = texture(bayerTex, uv + vec2(0.0,  2.0 * texelSize.y)).r;
            float e2 = texture(bayerTex, uv + vec2( 2.0 * texelSize.x, 0.0)).r;
            float w2 = texture(bayerTex, uv + vec2(-2.0 * texelSize.x, 0.0)).r;

            float gradV = abs(n1 - s1) + abs(2.0 * c - n2 - s2);
            float gradH = abs(e1 - w1) + abs(2.0 * c - e2 - w2);
            float wDir = gradH / max(gradH + gradV, 1e-5);
            float gInterp = mix((e1 + w1) * 0.5, (n1 + s1) * 0.5, wDir);

            ivec2 px = ivec2(uv / texelSize);
            int rx = px.x & 1;
            int ry = px.y & 1;
            // Exact Android SENSOR_INFO_COLOR_FILTER_ARRANGEMENT mapping:
            // 0=RGGB, 1=GRBG, 2=GBRG, 3=BGGR
            // mapped: 0=R, 1=Gb (G on B row), 2=Gr (G on R row), 3=B
            int mapped = 0;
            if (cfaPattern == 0) { // RGGB: (0,0)=R, (1,0)=Gr, (0,1)=Gb, (1,1)=B
                mapped = (ry == 0) ? ((rx == 0) ? 0 : 2) : ((rx == 0) ? 1 : 3);
            } else if (cfaPattern == 1) { // GRBG: (0,0)=Gr, (1,0)=R, (0,1)=B, (1,1)=Gb
                mapped = (ry == 0) ? ((rx == 0) ? 2 : 0) : ((rx == 0) ? 3 : 1);
            } else if (cfaPattern == 2) { // GBRG: (0,0)=Gb, (1,0)=B, (0,1)=R, (1,1)=Gr
                mapped = (ry == 0) ? ((rx == 0) ? 1 : 3) : ((rx == 0) ? 0 : 2);
            } else { // BGGR: (0,0)=B, (1,0)=Gb, (0,1)=Gr, (1,1)=R
                mapped = (ry == 0) ? ((rx == 0) ? 3 : 1) : ((rx == 0) ? 2 : 0);
            }
            float ne = texture(bayerTex, uv + vec2( texelSize.x, -texelSize.y)).r;
            float nw = texture(bayerTex, uv + vec2(-texelSize.x, -texelSize.y)).r;
            float se = texture(bayerTex, uv + vec2( texelSize.x,  texelSize.y)).r;
            float sw = texture(bayerTex, uv + vec2(-texelSize.x,  texelSize.y)).r;
            float diagAvg = (ne + nw + se + sw) * 0.25;

            if (mapped == 0) return vec3(c, gInterp, diagAvg);
            if (mapped == 3) return vec3(diagAvg, gInterp, c);
            if (mapped == 2) return vec3((e1 + w1) * 0.5, c, (n1 + s1) * 0.5);
            return vec3((n1 + s1) * 0.5, c, (e1 + w1) * 0.5);
        }

        // LMMSE-inspired minimum-variance directional estimate for high-ISO shadows
        vec3 demosaicLmmseSample(sampler2D bayerTex, vec2 uv, vec2 texelSize, int cfaPattern) {
            vec3 rcd = demosaicRcdSample(bayerTex, uv, texelSize, cfaPattern);
            vec3 avg = (
                demosaicRcdSample(bayerTex, uv + vec2(texelSize.x, 0.0), texelSize, cfaPattern) +
                demosaicRcdSample(bayerTex, uv - vec2(texelSize.x, 0.0), texelSize, cfaPattern) +
                demosaicRcdSample(bayerTex, uv + vec2(0.0, texelSize.y), texelSize, cfaPattern) +
                demosaicRcdSample(bayerTex, uv - vec2(0.0, texelSize.y), texelSize, cfaPattern)
            ) * 0.25;
            // Suppress high-frequency chroma noise while preserving luminance detail
            float yRcd = dot(rcd, vec3(0.2126, 0.7152, 0.0722));
            float yAvg = dot(avg, vec3(0.2126, 0.7152, 0.0722));
            vec3 chroma = avg - vec3(yAvg);
            return max(vec3(yRcd) + chroma, vec3(0.0));
        }
    """.trimIndent()
}
