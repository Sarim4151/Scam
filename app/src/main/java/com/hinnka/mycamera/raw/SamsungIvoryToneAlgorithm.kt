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
            ${RawDisplayGamut.GLSL}
            vec3 applySamsungIvory(vec3 linearSrgb) {
                vec3 rgb = max(linearSrgb, vec3(0.0));
                float y = dot(rgb, vec3(0.2126, 0.7152, 0.0722));

                // 1. Soft velvety perceptual display-gamma S-curve (clean warm midtones & rich true blacks)
                if (y > 1e-5) {
                    float ySdr = min(y, 1.0);
                    float yHead = max(y - 1.0, 0.0);
                    float d = pow(max(ySdr, 1e-6), 1.0 / 2.2);
                    float c = clamp((d - 0.43) * 1.12 + 0.43, 0.0, 1.0);
                    float s = mix(c, c * c * (3.0 - 2.0 * c), 0.22);
                    float matteToe = 0.002 * smoothstep(0.0, 0.015, y) * (1.0 - smoothstep(0.015, 0.22, y));
                    float shaped = max(pow(max(s, 1e-6), 2.2) + yHead * 0.62 + matteToe, 0.0);
                    rgb *= clamp(shaped / max(y, 1e-5), 0.0, 6.0);
                }

                // 2. Signature Samsung Ivory color balance:
                //    Subtle cool-slate shadow depth + creamy warm-ivory highlight tint.
                float yMid = clamp(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
                float shMask = smoothstep(0.0, 0.03, yMid) * (1.0 - smoothstep(0.03, 0.30, yMid));
                float hiMask = smoothstep(0.45, 0.92, yMid);
                rgb += vec3(-0.002, 0.0005, 0.003) * shMask;
                rgb += vec3(0.010, 0.006, -0.007) * hiMask;
                rgb = max(rgb, vec3(0.0));

                // 3. Luma-normalized creamy skin protection & restrained foliage greens
                float yNorm = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 1e-4);
                float invY = 1.0 / yNorm;
                float skinMask = smoothstep(0.0, 0.36, (rgb.r - rgb.b) * invY) *
                    (1.0 - smoothstep(0.25, 0.75, abs((rgb.r - rgb.g) - (rgb.g - rgb.b)) * invY)) *
                    smoothstep(0.005, 0.03, yNorm);
                float greenExcess = max((rgb.g - max(rgb.r, rgb.b)) * invY, 0.0);
                float greenMask = smoothstep(0.08, 0.55, greenExcess) * smoothstep(0.005, 0.03, yNorm);
                float sat = 1.14 - 0.08 * greenMask - 0.04 * skinMask;
                float peakPre = max(rgb.r, max(rgb.g, rgb.b));
                float sScale = peakPre > 1.0 ? (1.0 / peakPre) : 1.0;
                vec3 gRgb = pow(max(clamp(rgb * sScale, 0.0, 1.0), vec3(1e-6)), vec3(1.0 / 2.2));
                float gY = dot(gRgb, vec3(0.2126, 0.7152, 0.0722));
                vec3 gOut = max(mix(vec3(gY), gRgb, sat), vec3(0.0));
                rgb = (pow(max(gOut, vec3(1e-6)), vec3(2.2)) / max(sScale, 1e-4)) * 1.05;
                float yPost = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                rgb += vec3(0.016, 0.008, -0.009) * (skinMask * (1.0 - hiMask * 0.5) * smoothstep(0.0, 0.03, yPost));
                rgb = max(rgb, vec3(0.0));

                // 4. Clean photographic highlight shoulder driven by peak channel
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float peak = max(rgb.r, max(rgb.g, rgb.b));
                float driver = max(luma, peak);
                const float knee = 0.78;
                const float ceiling = 1.02;
                if (driver > knee) {
                    float excess = driver - knee;
                    float head = ceiling - knee;
                    float rolled = knee + head * (excess / (excess + head));
                    float desat = smoothstep(0.80, 1.00, rolled) * 0.14;
                    vec3 chromaDir = rgb / max(driver, 1e-5);
                    rgb = mix(chromaDir, vec3(1.0, 0.99, 0.97), desat) * rolled;
                }
                return max(rgb, vec3(0.0));
            }

            vec3 applyEngineTone(vec3 color) {
                return uOutputTransform * applySamsungIvory(color);
            }
        """.trimIndent(),
    )
}

internal class SamsungIvoryToneAlgorithm(quad: RawFullscreenQuad) :
    RawRenderingEngineToneAlgorithm(quad, SamsungIvoryToneShader.DEFINITION)
