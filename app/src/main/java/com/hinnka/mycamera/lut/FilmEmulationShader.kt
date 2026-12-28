package com.hinnka.mycamera.lut

import android.opengl.GLES30

/**
 * 35mm PCG silver-halide 3-octave midtone-weighted organic grain & physical warm red-orange
 * highlight halation in linear space before OETF (MIT reference: claudiofabian-sudo/grainlight).
 */
data class FilmEmulationParams(
    val grainAmount: Float = 0f,     // 0..1
    val halationAmount: Float = 0f,  // 0..1
    val seed: Float = 1f,
)

object FilmEmulationShader {
    val GLSL_UNIFORMS = """
        uniform float uFilmPcgGrain;
        uniform float uFilmHalation;
        uniform float uFilmSeed;
    """.trimIndent()

    val GLSL_FUNCTIONS = """
        uint pcgHash(uint v) {
            uint state = v * 747796405u + 2891336453u;
            uint word = ((state >> ((state >> 28u) + 4u)) ^ state) * 277803737u;
            return (word >> 22u) ^ word;
        }

        float pcgNoise(ivec2 px, uint s) {
            uint h = pcgHash(uint(px.x) ^ pcgHash(uint(px.y) ^ s));
            return float(h) * (1.0 / 4294967295.0) - 0.5;
        }

        vec3 applyFilmGrainAndHalationLinear(vec3 linearRgb, vec2 fragPx, vec3 neighborAvgRgb) {
            vec3 outRgb = max(linearRgb, vec3(0.0));
            if (uFilmHalation > 0.001) {
                float nY = dot(neighborAvgRgb, vec3(0.2126, 0.7152, 0.0722));
                float haloEnergy = smoothstep(0.55, 1.35, nY);
                // Physical warm red-orange anti-halation scatter
                outRgb += vec3(0.85, 0.24, 0.05) * haloEnergy * uFilmHalation * 0.28;
            }
            if (uFilmPcgGrain > 0.001) {
                uint s = uint(uFilmSeed * 997.0);
                ivec2 p = ivec2(fragPx);
                float g1 = pcgNoise(p, s);
                float g2 = pcgNoise(p / 2, s + 17u);
                float g3 = pcgNoise(p / 4, s + 53u);
                float octave = g1 * 0.55 + g2 * 0.30 + g3 * 0.15;
                float y = dot(outRgb, vec3(0.2126, 0.7152, 0.0722));
                // Perceptual midtone-weighted organic silver-halide envelope (peaks near 18% grey, not highlights)
                float py = sqrt(clamp(y, 0.0, 1.0));
                float weight = 4.0 * py * (1.0 - py);
                outRgb = max(outRgb + vec3(octave * weight * uFilmPcgGrain * 0.08), vec3(0.0));
            }
            return outRgb;
        }
    """.trimIndent()

    fun bind(program: Int, p: FilmEmulationParams) {
        GLES30.glUniform1f(GlUniformCache.loc(program, "uFilmPcgGrain"), p.grainAmount.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uFilmHalation"), p.halationAmount.coerceIn(0f, 1f))
        GLES30.glUniform1f(GlUniformCache.loc(program, "uFilmSeed"), p.seed)
    }
}
