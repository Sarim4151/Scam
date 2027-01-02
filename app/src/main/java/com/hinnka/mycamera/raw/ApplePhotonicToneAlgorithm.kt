package com.hinnka.mycamera.raw

import android.content.Context
import android.opengl.GLES30

enum class ApplePhotonicStyle(
    val tone: Float,
    val warmth: Float,
    val colour: Float,
) {
    Standard(0.0f, 0.0f, 0.0f),
    Bright(0.28f, 0.05f, 0.06f),
    Amber(-0.08f, 0.34f, 0.08f),
    Gold(0.12f, 0.28f, 0.14f),
    CoolRose(-0.06f, -0.24f, 0.08f),
}

/**
 * Apple Photonic engine: loads `Apple iPhone18,2 back camera Adobe Standard.dcp` (with
 * clean matrix fallback), applies neutral-warm skin protection, conservative saturation,
 * smooth highlight rolloff, and Photographic Style presets in linear working space.
 */
internal object ApplePhotonicToneShader {
    const val DCP_ASSET_PATH = "dcp/Apple iPhone18,2 back camera Adobe Standard.dcp"

    private val FALLBACK_MATRIX = floatArrayOf(
        1.035f, -0.025f, -0.010f,
        -0.012f, 1.012f, 0.000f,
        -0.005f, -0.020f, 1.025f,
    )

    fun loadDcp(context: Context): EngineDcpLoader.LoadedDcp =
        EngineDcpLoader.load(
            context = context,
            assetPath = DCP_ASSET_PATH,
            id = "apple_iphone18_2_adobe_standard",
            fallbackMatrix = FALLBACK_MATRIX,
        )

    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
            uniform mat3 uAppleDcpMatrix;
            uniform vec3 uApplePhotographicStyle;
            ${DcpLookTableGlsl.UNIFORMS}
        """.trimIndent(),
        engineFunctions = """
            ${RawDisplayGamut.GLSL}
            ${DcpLookTableGlsl.FUNCTIONS}
            vec3 applyApplePhotonic(vec3 linearSrgb) {
                // Direct sRGB-domain Apple Photonic Engine (skip Adobe ProPhoto LookTable which muddies sRGB hues/sat).
                vec3 rgb = max(uAppleDcpMatrix * max(linearSrgb, vec3(0.0)), vec3(0.0));

                // Luminous perceptual Photonic S-curve (clean warm highlights, open shadows, true blacks)
                float y0 = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0);
                if (y0 > 1e-5) {
                    float ySdr = min(y0, 1.0);
                    float yHead = max(y0 - 1.0, 0.0);
                    float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                    float c = clamp((d - 0.42) * 1.18 + 0.42, 0.0, 1.0);
                    float s = mix(c, c * c * (3.0 - 2.0 * c), 0.26);
                    float linOut = max(pow(max(s, 1e-6), 2.2), 0.0) + yHead * 0.65;
                    rgb *= clamp(linOut / max(y0, 1e-5), 0.0, 6.0);
                }

                // Bright natural highlight rolloff: preserves midtones/skin up to 0.76 linear
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                const float knee = 0.76;
                const float ceiling = 1.0;
                if (luma > knee) {
                    float excess = luma - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.78, 0.98, rolled) * 0.16;
                    vec3 chromaDir = rgb / max(luma, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0), desat) * rolled;
                }

                // Skin-protected Photographic Style grading in linear light (luma-normalized so deep skin tones are protected)
                float y = clamp(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
                float chroma = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
                float invY = 1.0 / max(y, 1e-4);
                float chromaN = chroma * invY;
                float skin = smoothstep(0.0, 0.35, (rgb.r - rgb.b) * invY) *
                    (1.0 - smoothstep(0.25, 0.75, abs((rgb.r - rgb.g) - (rgb.g - rgb.b)) * invY)) *
                    smoothstep(0.04, 0.25, chromaN) * (1.0 - smoothstep(0.75, 1.35, chromaN)) *
                    smoothstep(0.005, 0.03, y);
                float protect = 1.0 - 0.65 * skin;

                // Perceptual gamma-space saturation with warm Photonic pop while keeping skin true & HDR intact
                float yPre = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0);
                float sScale = yPre > 1.0 ? (1.0 / yPre) : 1.0;
                vec3 gRgb = pow(max(clamp(rgb * sScale, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
                float gY = dot(gRgb, vec3(0.2126, 0.7152, 0.0722));
                float baseSat = mix(1.20, 1.06, skin);
                vec3 gOut = max(mix(vec3(gY), gRgb, baseSat + uApplePhotographicStyle.z * 0.40 * protect), vec3(0.0));
                rgb = pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(sScale, 1e-4);
                // Signature iPhone Photonic Engine hues: warm golden-amber midtones, soft yellow-greens, airy cyan-blue skies
                float gEx = max((rgb.g - max(rgb.r, rgb.b)) * invY, 0.0);
                float gMask = smoothstep(0.06, 0.45, gEx) * smoothstep(0.01, 0.05, y);
                float bEx = max((rgb.b - max(rgb.r, rgb.g)) * invY, 0.0);
                float bMask = smoothstep(0.06, 0.42, bEx) * smoothstep(0.01, 0.05, y);
                rgb = max(rgb * (vec3(1.0)
                    + vec3(0.045, 0.020, -0.040) * gMask   // warm olive-yellow foliage like iPhone
                    + vec3(-0.020, 0.018, 0.032) * bMask   // crisp airy cyan-blue skies
                    + vec3(0.032, 0.010, -0.024) * skin    // warm golden-peach skin
                ), vec3(0.0));
                float midGate = smoothstep(0.0, 0.04, y) * (1.0 - smoothstep(0.75, 0.98, y));
                float w = (uApplePhotographicStyle.y + 0.14) * protect * midGate;
                rgb = max(rgb * (vec3(1.0) + vec3(0.10, 0.022, -0.10) * w), vec3(0.0));
                rgb *= (1.06 + uApplePhotographicStyle.x * 0.18 * (1.0 - 0.3 * skin) * (1.0 - smoothstep(0.75, 0.96, y)));

                return max(rgb, vec3(0.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applyApplePhotonic(color);
            }
        """.trimIndent(),
    )
}

internal class ApplePhotonicToneAlgorithm(
    quad: RawFullscreenQuad,
    private val dcpTextures: DcpTextureResources,
) : RawRenderingEngineToneAlgorithm(quad, ApplePhotonicToneShader.DEFINITION) {
    override fun bindEngineResources(program: Int, input: RawEngineColorResources) {
        super.bindEngineResources(program, input)
        DcpLookTableGlsl.bind(
            program,
            dcpTextures,
            EngineDcpLoader.getCachedLookTable(ApplePhotonicToneShader.DCP_ASSET_PATH),
        )
        val matrix = input.appleDcpMatrix ?: RawToneMappingGl.identityMatrix3x3()
        GLES30.glUniformMatrix3fv(
            com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uAppleDcpMatrix"),
            1,
            false,
            RawToneMappingGl.transposeMatrix3x3(matrix),
            0,
        )
        val style = input.toneMappingParameters.applePhotonicStyle
        GLES30.glUniform3f(
            com.hinnka.mycamera.lut.GlUniformCache.loc(program, "uApplePhotographicStyle"),
            style.tone,
            style.warmth,
            style.colour,
        )
    }
}
