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
        """.trimIndent(),
        engineFunctions = """
            vec3 applyGalaxyS26(vec3 linearSrgb) {
                vec3 rgb = max(uGalaxyS26DcpMatrix * linearSrgb, vec3(0.0));
                float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));

                // Clean balanced shadow recovery (trimmed from 0.14 so blacks stay accurate)
                float lift = 1.0 + 0.07 * (1.0 - smoothstep(0.0, 0.22, clamp(y, 0.0, 1.0)));
                rgb *= lift;

                // Tame hyper-saturated foliage greens & protect skin tones
                float greenExcess = max(rgb.g - max(rgb.r, rgb.b), 0.0);
                float greenMask = smoothstep(0.02, 0.20, greenExcess);
                float skinMask = smoothstep(0.0, 0.08, rgb.r - rgb.b) *
                    (1.0 - smoothstep(0.08, 0.25, abs((rgb.r - rgb.g) - (rgb.g - rgb.b))));

                float yPost = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float satNatural = 0.96 - 0.10 * greenMask - 0.03 * skinMask;
                float satVivid = 1.14 - 0.08 * greenMask - 0.08 * skinMask;
                float sat = mix(satNatural, satVivid, clamp(uGalaxyS26Vivid, 0.0, 1.0));
                rgb = max(mix(vec3(yPost), rgb, sat), vec3(0.0));

                // Crisp Samsung highlight rolloff: preserves midtones up to 0.72 linear,
                // then smoothly compresses whites/clouds/HDR.
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                const float knee = 0.72;
                const float ceiling = 1.0;
                if (luma > knee) {
                    float excess = luma - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.74, 0.96, rolled) * 0.26;
                    vec3 chromaDir = rgb / max(luma, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0), desat) * rolled;
                }
                return clamp(rgb, vec3(0.0), vec3(1.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyGalaxyS26(color);
            }
        """.trimIndent(),
    )
}

internal class GalaxyS26ToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, GalaxyS26ToneShader.DEFINITION) {
    override fun bindEngineResources(program: Int, input: RawEngineColorResources) {
        super.bindEngineResources(program, input)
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
