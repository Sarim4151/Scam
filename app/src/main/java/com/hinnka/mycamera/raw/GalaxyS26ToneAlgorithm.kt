package com.hinnka.mycamera.raw

import android.content.Context
import android.opengl.GLES30

/**
 * Galaxy S26 engine: loads `Samsung Galaxy S26 Ultra Rear Wide Camera Adobe Standard.dcp`
 * (with clean matrix fallback), featuring restrained true-to-life greens/skin tones,
 * lifted clean shadows, and a Natural / Classic Vivid toggle.
 */
internal object GalaxyS26ToneShader {
    const val DCP_ASSET_PATH = "dcp/Samsung Galaxy S26 Ultra Rear Wide Camera Adobe Standard.dcp"

    private val FALLBACK_MATRIX = floatArrayOf(
        0.995f, -0.010f, 0.015f,
        -0.005f, 0.990f, 0.015f,
        -0.005f, -0.025f, 1.030f,
    )

    fun loadDcp(context: Context): EngineDcpLoader.LoadedDcp =
        EngineDcpLoader.load(
            context = context,
            assetPath = DCP_ASSET_PATH,
            id = "samsung_galaxy_s26_ultra_adobe_standard",
            fallbackMatrix = FALLBACK_MATRIX,
        )

    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
            uniform mat3 uGalaxyS26DcpMatrix;
            uniform float uGalaxyS26Vivid;
            ${DcpLookTableGlsl.UNIFORMS}
        """.trimIndent(),
        engineFunctions = """
            ${RawDisplayGamut.GLSL}
            ${DcpLookTableGlsl.FUNCTIONS}
            vec3 applyGalaxyS26(vec3 linearSrgb) {
                // Direct sRGB-domain Galaxy S26 grading (skip Adobe ProPhoto LookTable which muddies sRGB hues/sat).
                vec3 rgb = max(uGalaxyS26DcpMatrix * max(linearSrgb, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));

                // Luminous perceptual Samsung S-curve: deep true blacks + crisp midtone lift + bright clean whites
                float vivid = clamp(uGalaxyS26Vivid, 0.0, 1.0);
                if (y > 1e-5) {
                    float ySdr = min(y, 1.0);
                    float yHead = max(y - 1.0, 0.0);
                    float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                    float contrast = mix(1.22, 1.32, vivid);
                    float pivot = 0.41;
                    float c = clamp((d - pivot) * contrast + pivot, 0.0, 1.0);
                    float s = mix(c, c * c * (3.0 - 2.0 * c), mix(0.28, 0.40, vivid));
                    float linOut = max(pow(max(s, 1e-6), 2.2), 0.0) + yHead * 0.65;
                    rgb *= clamp(linOut / max(y, 1e-5), 0.0, 6.0);
                }

                // Luma-normalized skin & green masks (keeps skin natural while sky blues & foliage pop like S26)
                float yNorm = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 1e-4);
                float invY = 1.0 / yNorm;
                float greenExcess = max((rgb.g - max(rgb.r, rgb.b)) * invY, 0.0);
                float greenMask = smoothstep(0.08, 0.55, greenExcess) * smoothstep(0.005, 0.03, yNorm);
                float blueExcess = max((rgb.b - max(rgb.r, rgb.g)) * invY, 0.0);
                float blueMask = smoothstep(0.06, 0.45, blueExcess) * smoothstep(0.01, 0.05, yNorm);
                float skinMask = smoothstep(0.0, 0.35, (rgb.r - rgb.b) * invY) *
                    (1.0 - smoothstep(0.25, 0.75, abs((rgb.r - rgb.g) - (rgb.g - rgb.b)) * invY)) *
                    smoothstep(0.005, 0.03, yNorm);

                float satNatural = 1.24 + 0.08 * blueMask - 0.04 * greenMask - 0.08 * skinMask;
                float satVivid = 1.44 + 0.12 * blueMask - 0.02 * greenMask - 0.14 * skinMask;
                float sat = mix(satNatural, satVivid, vivid);
                float peakPre = max(rgb.r, max(rgb.g, rgb.b));
                float sScale = peakPre > 1.0 ? (1.0 / peakPre) : 1.0;
                vec3 gRgb = pow(max(clamp(rgb * sScale, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
                float gY = dot(gRgb, vec3(0.2126, 0.7152, 0.0722));
                float gChroma = max(gRgb.r, max(gRgb.g, gRgb.b)) - min(gRgb.r, min(gRgb.g, gRgb.b));
                float effSat = sat + mix(0.14, 0.22, vivid) * (1.0 - clamp(gChroma, 0.0, 1.0)) * (1.0 - 0.5 * skinMask);
                vec3 gOut = max(mix(vec3(gY), gRgb, effSat), vec3(0.0));
                rgb = (pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(sScale, 1e-4)) * 1.08;

                // Subtle cool-crisp Samsung white balance (removes muddy greenish-grey cast)
                rgb *= vec3(1.012, 0.996, 1.018);

                // Clean luminous highlight rolloff preserving crisp whites
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                const float knee = 0.84;
                const float ceiling = 1.05;
                if (luma > knee) {
                    float excess = luma - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.86, 1.03, rolled) * 0.10;
                    vec3 chromaDir = rgb / max(luma, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0), desat) * rolled;
                }
                return max(rgb, vec3(0.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyGalaxyS26(color);
            }
        """.trimIndent(),
    )
}

internal class GalaxyS26ToneAlgorithm(
    quad: RawFullscreenQuad,
    private val dcpTextures: DcpTextureResources,
) : RawRenderingEngineToneAlgorithm(quad, GalaxyS26ToneShader.DEFINITION) {
    override fun bindEngineResources(program: Int, input: RawEngineColorResources) {
        super.bindEngineResources(program, input)
        DcpLookTableGlsl.bind(
            program,
            dcpTextures,
            EngineDcpLoader.getCachedLookTable(GalaxyS26ToneShader.DCP_ASSET_PATH),
        )
        val matrix = input.galaxyS26DcpMatrix ?: RawToneMappingGl.identityMatrix3x3()
        GLES30.glUniformMatrix3fv(
            com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uGalaxyS26DcpMatrix"),
            1,
            false,
            RawToneMappingGl.transposeMatrix3x3(matrix),
            0,
        )
        GLES30.glUniform1f(
            com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uGalaxyS26Vivid"),
            if (input.toneMappingParameters.galaxyS26Vivid) 1f else 0f,
        )
    }
}
