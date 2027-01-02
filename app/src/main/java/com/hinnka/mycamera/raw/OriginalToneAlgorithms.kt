package com.hinnka.mycamera.raw

/**
 * Shared GLSL definition builder and algorithm wrappers for the four ported linear-domain
 * rendering engines (`NeutralTone`, `SoftPortrait`, `SilverMonochrome`, `SonyInspiredNatural`).
 */
internal object OriginalToneShaders {

    private data class Params(
        val contrastPower: Float,
        val shoulderKnee: Float,
        val monochrome: Boolean = false,
        val baseChromaScale: Float = 1.0f,
        val highlightDesaturation: Float = 0.0f,
    )

    private fun buildDefinition(params: Params): RawEngineToneShaderDefinition {
        val shapeLine = if (params.contrastPower == 1.0f) {
            "float shaped = y;"
        } else {
            """
                float ySdr = min(y, 1.0);
                float yHead = max(y - 1.0, 0.0);
                float dG = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                float cG = clamp((dG - 0.42) * ${params.contrastPower} + 0.42, 0.0, 1.0);
                float sG = mix(cG, cG * cG * (3.0 - 2.0 * cG), 0.24);
                float shaped = max(pow(max(sG, 1e-6), 2.2) + yHead * 0.62, 0.0);
            """.trimIndent()
        }

        val postShoulder = if (params.monochrome) {
            "return uOutputTransform * vec3(outY);"
        } else {
            val chromaExpr = if (params.highlightDesaturation > 0.0f) {
                "${params.baseChromaScale} * (1.0 - ${params.highlightDesaturation} * smoothstep(0.60, 1.0, outY))"
            } else {
                "${params.baseChromaScale}"
            }
            """
                float chromaScale = $chromaExpr;
                vec3 scaled = max(rgb * (outY / y), vec3(0.0));
                float sScale = outY > 1.0 ? (1.0 / outY) : 1.0;
                vec3 gRgb = pow(max(clamp(scaled * sScale, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
                float gY = dot(gRgb, vec3(0.2126, 0.7152, 0.0722));
                vec3 gOut = max(mix(vec3(gY), gRgb, chromaScale), vec3(0.0));
                return uOutputTransform * (pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(sScale, 1e-4));
            """.trimIndent()
        }

        val functions = """
            float rookShoulder(float y, float knee) {
                if (y <= knee) return y;
                float excess = y - knee;
                float head = 1.0 - knee;
                return knee + head * (excess / (excess + head));
            }

            vec3 applyEngineTone(vec3 color) {
                // Tone-map in linear sRGB working space so Rec.709 luma coeffs stay exact
                // regardless of whether uOutputTransform targets sRGB or Display P3.
                vec3 rgb = max(color, vec3(0.0));
                float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                if (y <= 0.000001) return vec3(0.0);
                $shapeLine
                float outY = rookShoulder(shaped, ${params.shoulderKnee});
                $postShoulder
            }
        """.trimIndent()

        return RawEngineToneShaderDefinition(
            engineUniforms = RawEngineTonePass.OUTPUT_TRANSFORM_COMBINED_UNIFORMS,
            engineFunctions = functions,
            includeAdobeProfilePipeline = false,
        )
    }

    val NEUTRAL_TONE_DEFINITION = buildDefinition(
        Params(contrastPower = 1.08f, shoulderKnee = 0.84f, baseChromaScale = 1.06f),
    )

    val SOFT_PORTRAIT_DEFINITION = buildDefinition(
        Params(contrastPower = 0.98f, shoulderKnee = 0.78f, baseChromaScale = 1.02f),
    )

    val SILVER_MONOCHROME_DEFINITION = buildDefinition(
        Params(contrastPower = 1.24f, shoulderKnee = 0.82f, monochrome = true),
    )

    val SONY_INSPIRED_NATURAL_DEFINITION = buildDefinition(
        Params(
            contrastPower = 1.12f,
            shoulderKnee = 0.82f,
            baseChromaScale = 1.12f,
            highlightDesaturation = 0.12f,
        ),
    )
}

internal class NeutralToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OriginalToneShaders.NEUTRAL_TONE_DEFINITION)

internal class SoftPortraitToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OriginalToneShaders.SOFT_PORTRAIT_DEFINITION)

internal class SilverMonochromeToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OriginalToneShaders.SILVER_MONOCHROME_DEFINITION)

internal class SonyInspiredNaturalToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, OriginalToneShaders.SONY_INSPIRED_NATURAL_DEFINITION)
