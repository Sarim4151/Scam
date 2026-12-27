package com.hinnka.mycamera.raw

/**
 * Samsung Ivory rendering engine:
 * Inspired by Samsung's signature Ivory filter color science:
 * - Natural, creamy skin tones with protected peach/rose hues
 * - Warm ivory highlights (soft champagne tint above 0.45 linear, never glowing white)
 * - Soft, velvety S-curve contrast with gently lifted matte shadows
 * - Muted, tasteful foliage greens and refined midnight-teal / cool-slate blues
 * - Natural photographic highlight rolloff (knee = 0.50, ceiling = 0.95)
 */
internal object SamsungIvoryToneShader {
    val DEFINITION = RawEngineToneShaderDefinition(
        engineUniforms = """
            uniform mat3 uOutputTransform;
        """.trimIndent(),
        engineFunctions = """
            vec3 applySamsungIvory(vec3 linearSrgb) {
                vec3 rgb = max(linearSrgb, vec3(0.0));
                float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));

                // 1. Soft velvety tone curve anchored cleanly at middle gray (0.18 -> 0.18 linear)
                //    with gently lifted matte shadows (no harsh crushed blacks).
                if (y > 1e-5) {
                    float lifted = 0.18 * pow(y / 0.18, 0.94);
                    float matteToe = 0.006 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.22, y));
                    float shaped = max(lifted + matteToe, 0.0);
                    rgb *= shaped / y;
                }

                // 2. Signature Samsung Ivory color balance:
                //    Subtle cool-slate shadow depth + creamy warm-ivory highlight veil.
                float yMid = clamp(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
                float shMask = smoothstep(0.0, 0.03, yMid) * (1.0 - smoothstep(0.03, 0.30, yMid));
                float hiMask = smoothstep(0.40, 0.92, yMid);
                rgb += vec3(-0.002, 0.0005, 0.0035) * shMask;   // gentle cool slate-teal shadow undertone
                rgb += vec3(0.014, 0.009, -0.010) * hiMask;     // warm ivory cream highlights
                rgb = max(rgb, vec3(0.0));

                // 3. Natural creamy skin protection & restrained foliage greens
                float skinMask = smoothstep(0.0, 0.09, rgb.r - rgb.b) *
                    (1.0 - smoothstep(0.08, 0.26, abs((rgb.r - rgb.g) - (rgb.g - rgb.b))));
                float greenExcess = max(rgb.g - max(rgb.r, rgb.b), 0.0);
                float greenMask = smoothstep(0.02, 0.18, greenExcess);
                float yPost = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float sat = 0.93 - 0.14 * greenMask - 0.04 * skinMask;
                rgb = mix(vec3(yPost), rgb, sat);
                // Gentle peach-cream shift on skin midtones (gated above pure black)
                rgb += vec3(0.006, 0.002, -0.003) * (skinMask * (1.0 - hiMask * 0.5) * smoothstep(0.0, 0.03, yPost));
                rgb = max(rgb, vec3(0.0));

                // 4. Matte photographic highlight shoulder (zero glowing/emissive whites)
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                const float knee = 0.62;
                const float ceiling = 0.98;
                if (luma > knee) {
                    float excess = luma - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.65, 0.95, rolled) * 0.24;
                    vec3 chromaDir = rgb / max(luma, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0, 0.985, 0.955), desat) * rolled;
                }
                return clamp(rgb, vec3(0.0), vec3(1.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applySamsungIvory(color);
            }
        """.trimIndent(),
    )
}

internal class SamsungIvoryToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, SamsungIvoryToneShader.DEFINITION)
