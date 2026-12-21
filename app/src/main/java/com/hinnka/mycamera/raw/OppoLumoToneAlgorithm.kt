package com.hinnka.mycamera.raw

import android.content.Context
import android.opengl.GLES30

/**
 * Oppo Lumo + Hasselblad X1D-50 hybrid engine (Display P3 linear working space).
 * Combines OPPO Find X8 Ultra & Hasselblad X1D-50 DCP colorimetry with velvety shadows,
 * natural un-oversharpened micro-contrast, and optional XPAN (65:24) aspect framing.
 */
internal object OppoLumoToneShader {
    const val OPPO_DCP_ASSET_PATH = "dcp/OPPO Find X8 Ultra back camera 8.67mm f1.8 Adobe Standard.dcp"
    const val HASSELBLAD_DCP_ASSET_PATH = "dcp/Hasselblad X1D-50 Adobe Standard.dcp"

    private val FALLBACK_MATRIX = floatArrayOf(
        1.03f, -0.02f, -0.01f,
        -0.01f, 1.02f, -0.01f,
        0.00f, -0.02f, 1.02f,
    )

    fun loadDcp(context: Context): EngineDcpLoader.LoadedDcp {
        val oppo = EngineDcpLoader.load(
            context = context,
            assetPath = OPPO_DCP_ASSET_PATH,
            id = "oppo_find_x8_ultra_adobe_standard",
            fallbackMatrix = FALLBACK_MATRIX,
        )
        val hasselblad = EngineDcpLoader.load(
            context = context,
            assetPath = HASSELBLAD_DCP_ASSET_PATH,
            id = "hasselblad_x1d_50_adobe_standard",
            fallbackMatrix = FALLBACK_MATRIX,
        )
        val blended = FloatArray(9) { idx ->
            0.55f * oppo.srgbMatrix[idx] + 0.45f * hasselblad.srgbMatrix[idx]
        }
        return EngineDcpLoader.LoadedDcp(
            assetPath = "${oppo.assetPath}+${hasselblad.assetPath}",
            profile = hasselblad.profile ?: oppo.profile,
            loaded = oppo.loaded || hasselblad.loaded,
            srgbMatrix = blended,
        )
    }

    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
            uniform mat3 uOppoLumoDcpMatrix;
        """.trimIndent(),
        engineFunctions = """
            vec3 applyOppoLumoHasselblad(vec3 linearP3) {
                vec3 rgb = max(uOppoLumoDcpMatrix * linearP3, vec3(0.0));
                float y = dot(rgb, vec3(0.2290, 0.6917, 0.0793));

                // Velvety Hasselblad shadow toe + natural midtone micro-contrast anchored at 0.18
                if (y > 1e-5) {
                    float shaped = 0.18 * pow(y / 0.18, 0.96) * (1.0 - 0.04 * exp(-y * 6.0));
                    rgb *= shaped / y;
                }

                // Clean Hasselblad shoulder rolloff: preserves bright whites up to 0.78 linear
                // while smoothly compressing speculars & HDR > 1.0 without hard clipping.
                float lumaPost = dot(rgb, vec3(0.2290, 0.6917, 0.0793));
                const float knee = 0.78;
                if (lumaPost > knee) {
                    float excess = lumaPost - knee;
                    float rolled = knee + (1.0 - knee) * (excess / (excess + (1.0 - knee) * 0.45));
                    float desat = smoothstep(0.82, 1.0, rolled) * 0.24;
                    vec3 chromaDir = rgb / max(lumaPost, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0), desat) * rolled;
                }
                return clamp(rgb, vec3(0.0), vec3(1.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyOppoLumoHasselblad(color);
            }
        """.trimIndent(),
    )
}

internal class OppoLumoToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OppoLumoToneShader.DEFINITION) {
    override fun bindEngineResources(program: Int, input: RawEngineColorResources) {
        super.bindEngineResources(program, input)
        val matrix = input.oppoLumoDcpMatrix ?: RawToneMappingGl.identityMatrix3x3()
        GLES30.glUniformMatrix3fv(
            GLES30.glGetUniformLocation(program, "uOppoLumoDcpMatrix"),
            1,
            false,
            RawToneMappingGl.transposeMatrix3x3(matrix),
            0,
        )
    }
}
