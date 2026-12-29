package com.hinnka.mycamera.raw

/**
 * Pure-math digital-zoom detail enhancer:
 * 1. Crisp Catmull-Rom bicubic resampling with neighborhood anti-ringing clamp
 *    (sharper than bilinear `GL_LINEAR` without unsharp-mask halos).
 * 2. Automatic >2.5x zoom super-resolution policy recommending subtle Polyblur
 *    deconvolution and deeper multi-frame burst capture only on zoomed shots.
 */
object ZoomSuperResShader {
    const val AUTO_SUPER_RES_ZOOM_THRESHOLD = 2.0f
    const val AUTO_AI_UPSCALE_ZOOM_THRESHOLD = 2.0f
    const val TEXT_SHARP_ZOOM_THRESHOLD = 2.0f

    /**
     * Universal native max-zoom resolver: returns the highest zoom ratio exposed by
     * either `CONTROL_ZOOM_RATIO_RANGE.upper` or `SCALER_AVAILABLE_MAX_DIGITAL_ZOOM`
     * so devices that report higher zoom on either key unlock their full range.
     */
    fun resolveUniversalMaxZoom(zoomRangeUpper: Float?, maxDigitalZoom: Float?): Float {
        val a = zoomRangeUpper?.takeIf { it.isFinite() && it >= 1f } ?: 1f
        val b = maxDigitalZoom?.takeIf { it.isFinite() && it >= 1f } ?: 1f
        return maxOf(a, b)
    }

    data class ZoomPolicy(
        val shouldBoostBurstFrames: Boolean,
        val recommendedPolyblur: PolyblurMode,
        val recommendedPolyblurStrength: Float,
        val shouldRunAiUpscale: Boolean,
    )

    fun evaluate(zoomRatio: Float, autoAiEnabled: Boolean): ZoomPolicy {
        val highZoom = zoomRatio >= AUTO_SUPER_RES_ZOOM_THRESHOLD
        return ZoomPolicy(
            shouldBoostBurstFrames = highZoom,
            recommendedPolyblur = if (highZoom) PolyblurMode.SUBTLE else PolyblurMode.OFF,
            recommendedPolyblurStrength = if (highZoom) 0.55f else 0.0f,
            shouldRunAiUpscale = autoAiEnabled && zoomRatio >= AUTO_AI_UPSCALE_ZOOM_THRESHOLD,
        )
    }

    val GLSL_FUNCTIONS = """
        ${FidelityFxDetailPass.GLSL_FUNCTIONS}

        vec3 sampleCatmullRomAntiRing(sampler2D tex, vec2 uv, vec2 texSize) {
            vec2 samplePos = uv * texSize;
            vec2 texPos1 = floor(samplePos - 0.5) + 0.5;
            vec2 f = samplePos - texPos1;

            vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
            vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
            vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
            vec2 w3 = f * f * (-0.5 + 0.5 * f);

            vec2 w12 = w1 + w2;
            vec2 offset12 = w2 / max(w12, vec2(1e-5));

            vec2 texPos0 = (texPos1 - 1.0) / texSize;
            vec2 texPos3 = (texPos1 + 2.0) / texSize;
            vec2 texPos12 = (texPos1 + offset12) / texSize;

            vec3 c00 = texture(tex, vec2(texPos0.x,  texPos0.y)).rgb;
            vec3 c10 = texture(tex, vec2(texPos12.x, texPos0.y)).rgb;
            vec3 c20 = texture(tex, vec2(texPos3.x,  texPos0.y)).rgb;
            vec3 c01 = texture(tex, vec2(texPos0.x,  texPos12.y)).rgb;
            vec3 c11 = texture(tex, vec2(texPos12.x, texPos12.y)).rgb;
            vec3 c21 = texture(tex, vec2(texPos3.x,  texPos12.y)).rgb;
            vec3 c02 = texture(tex, vec2(texPos0.x,  texPos3.y)).rgb;
            vec3 c12 = texture(tex, vec2(texPos12.x, texPos3.y)).rgb;
            vec3 c22 = texture(tex, vec2(texPos3.x,  texPos3.y)).rgb;

            vec3 result =
                (c00 * w0.x + c10 * w12.x + c20 * w3.x) * w0.y +
                (c01 * w0.x + c11 * w12.x + c21 * w3.x) * w12.y +
                (c02 * w0.x + c12 * w12.x + c22 * w3.x) * w3.y;

            // Strict anti-ringing clamp against local 2x2 neighborhood
            vec3 minC = min(min(c11, c10), min(c01, min(c21, c12)));
            vec3 maxC = max(max(c11, c10), max(c01, max(c21, c12)));
            return clamp(result, minC, maxC);
        }
    """.trimIndent()
}
