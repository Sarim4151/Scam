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
            "float shaped = 0.18 * pow(y / 0.18, ${params.contrastPower});"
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
                vec3 delta = (rgb / y - vec3(1.0)) * outY * chromaScale;
                // Fit along the hue direction toward equal-channel grey instead of clipping channels.
                float fit = 1.0;
                for (int c = 0; c < 3; c++) {
                    if (delta[c] > 0.0) {
                        fit = min(fit, (1.0 - outY) / delta[c]);
                    } else if (delta[c] < 0.0) {
                        fit = min(fit, -outY / delta[c]);
                    }
                }
                return uOutputTransform * (vec3(outY) + delta * clamp(fit, 0.0, 1.0));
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
        Params(contrastPower = 1.0f, shoulderKnee = 0.80f),
    )

    val SOFT_PORTRAIT_DEFINITION = buildDefinition(
        Params(contrastPower = 0.94f, shoulderKnee = 0.72f, baseChromaScale = 0.90f),
    )

    val SILVER_MONOCHROME_DEFINITION = buildDefinition(
        Params(contrastPower = 1.08f, shoulderKnee = 0.80f, monochrome = true),
    )

    val SONY_INSPIRED_NATURAL_DEFINITION = buildDefinition(
        Params(
            contrastPower = 1.02f,
            shoulderKnee = 0.76f,
            baseChromaScale = 0.95f,
            highlightDesaturation = 0.25f,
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
