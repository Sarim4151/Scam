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
                vec3 rgb = max(uGalaxyS26DcpMatrix * linearSrgb, vec3(0.0));
                rgb = applyEngineDcpLookTable(rgb, 0.75);
                float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));

                // True Samsung S-curve anchored at 0.18 (rich deep blacks, punchy crisp midtones)
                if (y > 1e-5) {
                    float contrast = mix(1.16, 1.24, clamp(uGalaxyS26Vivid, 0.0, 1.0));
                    float shaped = 0.18 * pow(y / 0.18, contrast);
                    rgb *= shaped / y;
                }

                // Luma-normalized masks so dark skin tones and shadow foliage stay accurately protected
                float yNorm = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 1e-4);
                float invY = 1.0 / yNorm;
                float greenExcess = max((rgb.g - max(rgb.r, rgb.b)) * invY, 0.0);
                float greenMask = smoothstep(0.08, 0.60, greenExcess) * smoothstep(0.005, 0.03, yNorm);
                float skinMask = smoothstep(0.0, 0.35, (rgb.r - rgb.b) * invY) *
                    (1.0 - smoothstep(0.25, 0.75, abs((rgb.r - rgb.g) - (rgb.g - rgb.b)) * invY)) *
                    smoothstep(0.005, 0.03, yNorm);

                float satNatural = 1.18 - 0.06 * greenMask - 0.05 * skinMask;
                float satVivid = 1.34 - 0.06 * greenMask - 0.09 * skinMask;
                float sat = mix(satNatural, satVivid, clamp(uGalaxyS26Vivid, 0.0, 1.0));
                float sScale = yNorm > 1.0 ? (1.0 / yNorm) : 1.0;
                vec3 gRgb = pow(max(clamp(rgb * sScale, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
                float gY = dot(gRgb, vec3(0.2126, 0.7152, 0.0722));
                vec3 gOut = max(mix(vec3(gY), gRgb, sat), vec3(0.0));
                rgb = (pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(sScale, 1e-4)) * 1.05;

                // Luminous Samsung highlight rolloff: preserves midtones up to 0.82 linear
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                const float knee = 0.82;
                const float ceiling = 1.04;
                if (luma > knee) {
                    float excess = luma - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.84, 1.02, rolled) * 0.12;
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
