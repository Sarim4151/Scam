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

    // Clean D65-neutral (row sums = 1.000) fallback matrices giving OPPO & Hasselblad distinct character
    private val OPPO_FALLBACK_MATRIX = floatArrayOf(
        1.040f, -0.025f, -0.015f,
        -0.012f, 1.020f, -0.008f,
        -0.006f, -0.024f, 1.030f,
    )
    private val HASSELBLAD_FALLBACK_MATRIX = floatArrayOf(
        1.072f, -0.048f, -0.024f,
        -0.024f, 1.038f, -0.014f,
        -0.010f, -0.036f, 1.046f,
    )

    fun loadDcp(context: Context): EngineDcpLoader.LoadedDcp {
        val oppo = EngineDcpLoader.load(
            context = context,
            assetPath = OPPO_DCP_ASSET_PATH,
            id = "oppo_find_x8_ultra_adobe_standard",
            fallbackMatrix = OPPO_FALLBACK_MATRIX,
        )
        val hasselblad = EngineDcpLoader.load(
            context = context,
            assetPath = HASSELBLAD_DCP_ASSET_PATH,
            id = "hasselblad_x1d_50_adobe_standard",
            fallbackMatrix = HASSELBLAD_FALLBACK_MATRIX,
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
            ${DcpLookTableGlsl.UNIFORMS}
        """.trimIndent(),
        engineFunctions = """
            ${RawDisplayGamut.GLSL}
            ${DcpLookTableGlsl.FUNCTIONS}
            vec3 applyOppoLumoHasselblad(vec3 linearP3) {
                // Direct P3-domain Oppo Lumo + Hasselblad X1D-50 (skip Adobe ProPhoto LookTable which muddies hues/sat).
                vec3 rgb = max(uOppoLumoDcpMatrix * max(linearP3, vec3(0.0)), vec3(0.0));
                float y = dot(rgb, vec3(0.2290, 0.6917, 0.0793));

                // Signature Hasselblad medium-format depth: rich velvety blacks + crisp perceptual midtones
                if (y > 1e-5) {
                    float ySdr = min(y, 1.0);
                    float yHead = max(y - 1.0, 0.0);
                    float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                    float c = clamp((d - 0.43) * 1.24 + 0.43, 0.0, 1.0);
                    float s = mix(c, c * c * (3.0 - 2.0 * c), 0.34);
                    float linOut = max(pow(max(s, 1e-6), 2.2), 0.0) + yHead * 0.62;
                    rgb *= clamp(linOut / max(y, 1e-5), 0.0, 6.0);
                }
                float yPre = max(dot(rgb, vec3(0.2290, 0.6917, 0.0793)), 0.0);
                float sScale = yPre > 1.0 ? (1.0 / yPre) : 1.0;
                vec3 gRgb = pow(max(clamp(rgb * sScale, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
                float gY = dot(gRgb, vec3(0.2290, 0.6917, 0.0793));
                vec3 gOut = max(mix(vec3(gY), gRgb, 1.22), vec3(0.0));
                rgb = (pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(sScale, 1e-4)) * 1.05;
                // Signature Hasselblad HNCS hues: deep non-neon forest greens, rich crimson reds, airy medium-format blues
                float yH = max(dot(rgb, vec3(0.2290, 0.6917, 0.0793)), 1e-4);
                float invYH = 1.0 / yH;
                float hGreen = smoothstep(0.06, 0.45, max(rgb.g - max(rgb.r, rgb.b), 0.0) * invYH) * smoothstep(0.01, 0.05, yH);
                float hRed = smoothstep(0.08, 0.42, max(rgb.r - max(rgb.g, rgb.b), 0.0) * invYH) * smoothstep(0.01, 0.05, yH);
                float hBlue = smoothstep(0.06, 0.42, max(rgb.b - max(rgb.r, rgb.g), 0.0) * invYH) * smoothstep(0.01, 0.05, yH);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(-0.045, 0.025, -0.020) * hGreen  // deep organic Hasselblad forest greens
                    + vec3(0.055, -0.020, -0.020) * hRed    // refined deep crimson reds
                    + vec3(-0.015, 0.012, 0.035) * hBlue    // airy dimensional blues
                ), vec3(0.0));
                // Subtle cool shadow / rich amber midtone split gated above true black so blacks stay neutral
                float ySplit = clamp(dot(rgb, vec3(0.2290, 0.6917, 0.0793)), 0.0, 1.0);
                float shW = smoothstep(0.0, 0.025, ySplit) * (1.0 - smoothstep(0.025, 0.28, ySplit));
                float mdW = 4.0 * ySplit * (1.0 - ySplit);
                rgb += vec3(-0.006, 0.0, 0.008) * shW + vec3(0.012, 0.003, -0.009) * mdW;
                rgb = max(rgb, vec3(0.0));

                // Extended Hasselblad medium-format shoulder rolloff
                float lumaPost = dot(rgb, vec3(0.2290, 0.6917, 0.0793));
                const float knee = 0.78;
                const float ceiling = 1.04;
                if (lumaPost > knee) {
                    float excess = lumaPost - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.80, 1.02, rolled) * 0.14;
                    vec3 chromaDir = rgb / max(lumaPost, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0), desat) * rolled;
                }
                return max(rgb, vec3(0.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyOppoLumoHasselblad(color);
            }
        """.trimIndent(),
    )
}

internal class OppoLumoToneAlgorithm(
    quad: RawFullscreenQuad,
    private val dcpTextures: DcpTextureResources,
) : RawRenderingEngineToneAlgorithm(quad, OppoLumoToneShader.DEFINITION) {
    override fun bindEngineResources(program: Int, input: RawEngineColorResources) {
        super.bindEngineResources(program, input)
        val lookTable = EngineDcpLoader.getCachedLookTable(OppoLumoToneShader.HASSELBLAD_DCP_ASSET_PATH)
            ?: EngineDcpLoader.getCachedLookTable(OppoLumoToneShader.OPPO_DCP_ASSET_PATH)
        DcpLookTableGlsl.bind(program, dcpTextures, lookTable)
        val matrix = input.oppoLumoDcpMatrix ?: RawToneMappingGl.identityMatrix3x3()
        GLES30.glUniformMatrix3fv(
            com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uOppoLumoDcpMatrix"),
            1,
            false,
            RawToneMappingGl.transposeMatrix3x3(matrix),
            0,
        )
    }
}
